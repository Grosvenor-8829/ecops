package com.ecops.service.agent;

import com.ecops.entity.AgentStep;
import com.ecops.entity.AgentTask;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按 taskId 维护 SSE 事件历史与订阅者。
 * <p>事件类型仅允许 {@code step} / {@code done} / {@code error}；data 为固定字段的合法 JSON。
 * 事件历史保存在内存中，便于 SSE 晚连接时回放；演示规模下不做持久化。</p>
 */
@Component
public class AgentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AgentEventPublisher.class);

    private static final long SSE_TIMEOUT_MS = 60_000L;
    private static final String EVENT_STEP = "step";
    private static final String EVENT_DONE = "done";
    private static final String EVENT_ERROR = "error";

    private final Map<Long, TaskChannel> channels = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    public AgentEventPublisher(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 推送 step 事件：固定字段 taskId / stepId / agentName / content / status / timestamp。
     */
    public void publishStep(Long taskId, Long stepId, String agentName, String content, String status) {
        publish(taskId, EVENT_STEP,
                stepData(taskId, stepId, agentName, content, status, Instant.now().getEpochSecond()),
                false);
    }

    /**
     * 推送 done 事件：固定字段 taskId / status / message / timestamp。
     */
    public void publishDone(Long taskId, String status, String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("status", status);
        data.put("message", sanitize(message));
        data.put("timestamp", Instant.now().getEpochSecond());
        publish(taskId, EVENT_DONE, data, true);
    }

    /**
     * 推送 error 事件：固定字段 taskId / status / message / timestamp。
     */
    public void publishError(Long taskId, String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("status", AgentTask.STATUS_FAILED);
        data.put("message", sanitize(message));
        data.put("timestamp", Instant.now().getEpochSecond());
        publish(taskId, EVENT_ERROR, data, true);
    }

    /**
     * 是否存在内存事件通道。
     */
    public boolean hasChannel(Long taskId) {
        return channels.containsKey(taskId);
    }

    /**
     * 订阅任务事件。
     * <p>若任务已结束且内存中没有事件通道，则直接补发一条终态事件并关闭连接。</p>
     */
    public ResponseBodyEmitter subscribe(Long taskId, String terminalStatus, String terminalMessage) {
        TaskChannel existing = channels.get(taskId);
        if (existing == null && terminalStatus != null) {
            return oneShotTerminal(taskId, terminalStatus, terminalMessage);
        }

        TaskChannel channel = channels.computeIfAbsent(taskId, id -> new TaskChannel());
        ResponseBodyEmitter emitter = new ResponseBodyEmitter(SSE_TIMEOUT_MS);
        boolean complete;
        try {
            synchronized (channel) {
                for (SseEvent event : channel.history) {
                    send(emitter, event);
                }
                complete = channel.terminal;
                if (!complete) {
                    channel.emitters.add(emitter);
                }
            }
        } catch (Exception e) {
            emitter.completeWithError(e);
            return emitter;
        }

        emitter.onCompletion(() -> removeEmitter(taskId, emitter));
        emitter.onTimeout(() -> {
            removeEmitter(taskId, emitter);
            emitter.complete();
        });
        emitter.onError(error -> removeEmitter(taskId, emitter));

        if (complete) {
            emitter.complete();
        }
        return emitter;
    }

    /**
     * 从数据库中的 agent_step 回放历史，再补发终态事件；用于应用重启后访问已结束任务。
     */
    public ResponseBodyEmitter subscribeTerminal(Long taskId,
                                                 List<AgentStep> steps,
                                                 String terminalStatus,
                                                 String terminalMessage) {
        ResponseBodyEmitter emitter = new ResponseBodyEmitter(SSE_TIMEOUT_MS);
        try {
            if (steps != null) {
                for (AgentStep step : steps) {
                    Map<String, Object> data = stepData(taskId, step.getId(), step.getAgentName(),
                            stepContent(step), step.getStatus(), stepTimestamp(step));
                    send(emitter, new SseEvent(EVENT_STEP, toJson(data)));
                }
            }
            send(emitter, terminalEvent(taskId, terminalStatus, terminalMessage));
            emitter.complete();
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    private ResponseBodyEmitter oneShotTerminal(Long taskId, String terminalStatus, String terminalMessage) {
        ResponseBodyEmitter emitter = new ResponseBodyEmitter(SSE_TIMEOUT_MS);
        try {
            send(emitter, terminalEvent(taskId, terminalStatus, terminalMessage));
            emitter.complete();
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    private SseEvent terminalEvent(Long taskId, String terminalStatus, String terminalMessage) {
        String message = terminalMessage == null || terminalMessage.isBlank()
                ? (AgentTask.STATUS_FAILED.equals(terminalStatus) ? "任务失败" : "任务完成")
                : terminalMessage;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("status", terminalStatus);
        data.put("message", sanitize(message));
        data.put("timestamp", Instant.now().getEpochSecond());
        String eventName = AgentTask.STATUS_FAILED.equals(terminalStatus) ? EVENT_ERROR : EVENT_DONE;
        return new SseEvent(eventName, toJson(data));
    }

    private void publish(Long taskId, String eventName, Map<String, Object> data, boolean terminal) {
        TaskChannel channel = channels.computeIfAbsent(taskId, id -> new TaskChannel());
        SseEvent event = new SseEvent(eventName, toJson(data));
        List<ResponseBodyEmitter> toComplete = new ArrayList<>();
        synchronized (channel) {
            if (channel.terminal) {
                return;
            }
            channel.history.add(event);
            for (ResponseBodyEmitter emitter : channel.emitters) {
                try {
                    send(emitter, event);
                } catch (Exception e) {
                    toComplete.add(emitter);
                }
            }
            channel.emitters.removeAll(toComplete);
            if (terminal) {
                channel.terminal = true;
                toComplete.addAll(channel.emitters);
                channel.emitters.clear();
            }
        }
        for (ResponseBodyEmitter emitter : toComplete) {
            try {
                emitter.complete();
            } catch (Exception e) {
                log.debug("SSE 连接关闭异常, taskId={}", taskId, e);
            }
        }
    }

    private void send(ResponseBodyEmitter emitter, SseEvent event) throws Exception {
        emitter.send("event: " + event.name() + "\ndata: " + event.data() + "\n\n");
    }

    private Map<String, Object> stepData(Long taskId, Long stepId, String agentName,
                                         String content, String status, long timestamp) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskId", taskId);
        data.put("stepId", stepId);
        data.put("agentName", agentName);
        data.put("content", sanitize(content));
        data.put("status", status);
        data.put("timestamp", timestamp);
        return data;
    }

    private String stepContent(AgentStep step) {
        String output = step.getOutputResult();
        return output == null || output.isBlank() ? step.getStatus() : output;
    }

    private long stepTimestamp(AgentStep step) {
        return step.getCreatedAt() == null
                ? Instant.now().getEpochSecond()
                : step.getCreatedAt().atZone(ZoneId.systemDefault()).toEpochSecond();
    }

    private String toJson(Map<String, Object> data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("SSE 事件序列化失败", e);
        }
    }

    private void removeEmitter(Long taskId, ResponseBodyEmitter emitter) {
        TaskChannel channel = channels.get(taskId);
        if (channel == null) {
            return;
        }
        synchronized (channel) {
            channel.emitters.remove(emitter);
        }
    }

    private String sanitize(String value) {
        return value == null ? "" : value.replace('\r', ' ').replace('\n', ' ');
    }

    private record SseEvent(String name, String data) {
    }

    private static final class TaskChannel {
        private final List<SseEvent> history = new ArrayList<>();
        private final List<ResponseBodyEmitter> emitters = new ArrayList<>();
        private boolean terminal;
    }
}
