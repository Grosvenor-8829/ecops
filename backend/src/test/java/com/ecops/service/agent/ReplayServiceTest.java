package com.ecops.service.agent;

import com.ecops.dto.ReplayEventVO;
import com.ecops.entity.AgentTask;
import com.ecops.entity.RunSnapshotEvent;
import com.ecops.mapper.AgentTaskMapper;
import com.ecops.mapper.RunSnapshotEventMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ReplayService 单元测试：任务校验、事件映射与空列表行为。
 */
class ReplayServiceTest {

    private RunSnapshotEventMapper runSnapshotEventMapper;
    private AgentTaskMapper agentTaskMapper;
    private ReplayService replayService;

    @BeforeEach
    void setUp() {
        runSnapshotEventMapper = mock(RunSnapshotEventMapper.class);
        agentTaskMapper = mock(AgentTaskMapper.class);
        replayService = new ReplayService(runSnapshotEventMapper, agentTaskMapper);
    }

    @Test
    void shouldReturnEventsInMapperOrder() {
        AgentTask task = new AgentTask();
        task.setId(9003L);
        task.setOrderNo("EC-DEV-E1-001");
        when(agentTaskMapper.selectById(9003L)).thenReturn(task);

        RunSnapshotEvent pending = event(1L, 10L, 9003L, "APPROVAL_PENDING", "{\"status\":\"PENDING\"}");
        RunSnapshotEvent approved = event(2L, 10L, 9003L, "APPROVAL_APPROVED", "{\"status\":\"APPROVED\"}");
        when(runSnapshotEventMapper.selectByTaskIdOrderById(9003L))
                .thenReturn(List.of(pending, approved));

        List<ReplayEventVO> result = replayService.listEvents(9003L);

        assertEquals(2, result.size());
        assertEquals(1L, result.get(0).getId());
        assertEquals("APPROVAL_PENDING", result.get(0).getEventType());
        assertEquals(10L, result.get(0).getSnapshotId());
        assertEquals(9003L, result.get(0).getTaskId());
        assertEquals("{\"status\":\"PENDING\"}", result.get(0).getPayload());
        assertEquals(LocalDateTime.of(2026, 12, 13, 16, 13, 14), result.get(0).getCreatedAt());
        assertEquals(2L, result.get(1).getId());
        assertEquals("APPROVAL_APPROVED", result.get(1).getEventType());
        verify(runSnapshotEventMapper).selectByTaskIdOrderById(9003L);
    }

    @Test
    void shouldReturnEmptyListWhenTaskHasNoEvents() {
        AgentTask task = new AgentTask();
        task.setId(1L);
        when(agentTaskMapper.selectById(1L)).thenReturn(task);
        when(runSnapshotEventMapper.selectByTaskIdOrderById(1L)).thenReturn(List.of());

        List<ReplayEventVO> result = replayService.listEvents(1L);

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldRejectMissingTask() {
        when(agentTaskMapper.selectById(9999L)).thenReturn(null);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> replayService.listEvents(9999L));

        assertTrue(exception.getMessage().contains("任务不存在"));
    }

    private RunSnapshotEvent event(Long id,
                                   Long snapshotId,
                                   Long taskId,
                                   String eventType,
                                   String payload) {
        RunSnapshotEvent event = new RunSnapshotEvent();
        event.setId(id);
        event.setSnapshotId(snapshotId);
        event.setTaskId(taskId);
        event.setEventType(eventType);
        event.setPayload(payload);
        event.setCreatedAt(LocalDateTime.of(2026, 12, 13, 16, 13, 14));
        return event;
    }
}
