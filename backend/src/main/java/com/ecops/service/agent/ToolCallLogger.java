package com.ecops.service.agent;

import com.ecops.entity.ToolCallLog;
import com.ecops.mapper.ToolCallLogMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 工具调用日志记录器。
 * <p>Agent 每次查询本地工具（Mapper）后写入 {@code tool_call_log}；
 * stepId 为空时跳过；日志写入失败不影响 Agent 主流程。</p>
 */
@Service
public class ToolCallLogger {

    private static final Logger log = LoggerFactory.getLogger(ToolCallLogger.class);

    private final ToolCallLogMapper toolCallLogMapper;
    private final ObjectMapper objectMapper;

    public ToolCallLogger(ToolCallLogMapper toolCallLogMapper, ObjectMapper objectMapper) {
        this.toolCallLogMapper = toolCallLogMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 记录一次工具调用。
     *
     * @param stepId   当前 agent_step 主键
     * @param toolName 工具名称
     * @param params   入参（序列化为 JSON）
     * @param response 返回（序列化为 JSON）
     */
    public void record(Long stepId, String toolName, Object params, Object response) {
        if (stepId == null) {
            log.debug("stepId 为空，跳过 tool_call_log, toolName={}", toolName);
            return;
        }
        ToolCallLog entry = new ToolCallLog();
        entry.setStepId(stepId);
        entry.setToolName(toolName);
        entry.setParams(toJson(params));
        entry.setResponse(toJson(response));
        try {
            toolCallLogMapper.insert(entry);
        } catch (Exception e) {
            log.warn("写入 tool_call_log 失败, stepId={}, toolName={}", stepId, toolName, e);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }
}
