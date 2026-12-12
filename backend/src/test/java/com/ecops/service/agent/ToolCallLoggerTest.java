package com.ecops.service.agent;

import com.ecops.entity.ToolCallLog;
import com.ecops.mapper.ToolCallLogMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * ToolCallLogger 单元测试。
 */
class ToolCallLoggerTest {

    private ToolCallLogMapper toolCallLogMapper;
    private ToolCallLogger toolCallLogger;

    @BeforeEach
    void setUp() {
        toolCallLogMapper = mock(ToolCallLogMapper.class);
        toolCallLogger = new ToolCallLogger(toolCallLogMapper, new ObjectMapper());
    }

    @Test
    void shouldRecordToolCallAsJson() {
        toolCallLogger.record(10L, "查订单状态",
                Map.of("orderNo", "EC001"),
                Map.of("status", 20));

        ArgumentCaptor<ToolCallLog> captor = ArgumentCaptor.forClass(ToolCallLog.class);
        verify(toolCallLogMapper).insert(captor.capture());
        ToolCallLog entry = captor.getValue();
        assertEquals(10L, entry.getStepId());
        assertEquals("查订单状态", entry.getToolName());
        assertTrue(entry.getParams().contains("EC001"));
        assertTrue(entry.getResponse().contains("20"));
    }

    @Test
    void shouldSkipWhenStepIdIsNull() {
        toolCallLogger.record(null, "查订单状态",
                Map.of("orderNo", "EC001"), null);

        verifyNoInteractions(toolCallLogMapper);
    }
}
