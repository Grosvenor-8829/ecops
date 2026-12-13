package com.ecops.service.agent;

import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.entity.ExperimentRun;
import com.ecops.mapper.ExperimentRunMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ExportService 单元测试：固定表头、字段顺序、空值占位与 CSV 转义。
 */
class ExportServiceTest {

    private ExperimentRunMapper experimentRunMapper;
    private ExportService exportService;

    @BeforeEach
    void setUp() {
        experimentRunMapper = mock(ExperimentRunMapper.class);
        exportService = new ExportService(experimentRunMapper);
    }

    @Test
    void shouldExportFixedHeaderAndRowsInOrder() {
        ExperimentRun full = run(1L, "E1 库存扣减失败协同", 1280L, 3560L,
                "SUCCESS", LocalDateTime.of(2026, 12, 13, 10, 0, 0));
        ExperimentRun empty = run(4L, null, null, null,
                "FAILED", LocalDateTime.of(2026, 12, 13, 10, 15, 0));
        when(experimentRunMapper.selectByBatch("demo-2026")).thenReturn(List.of(full, empty));

        String csv = exportService.exportCsv("demo-2026");
        String[] lines = csv.split("\r\n");

        assertEquals(3, lines.length);
        assertEquals("task_id,task_name,duration_ms,token_cost,status,created_at", lines[0]);
        assertEquals("1,E1 库存扣减失败协同,1280,3560,SUCCESS,2026-12-13 10:00:00", lines[1]);
        assertEquals("4,,,,FAILED,2026-12-13 10:15:00", lines[2]);
        verify(experimentRunMapper).selectByBatch("demo-2026");
    }

    @Test
    void shouldQuoteFieldsContainingCommaOrQuote() {
        ExperimentRun run = run(2L, "调拨,退款\"冲突\"", 10L, 20L,
                "SUCCESS", LocalDateTime.of(2026, 12, 13, 10, 5, 0));
        when(experimentRunMapper.selectByBatch("demo-2026")).thenReturn(List.of(run));

        String csv = exportService.exportCsv("demo-2026");
        String dataLine = csv.split("\r\n")[1];

        assertEquals("2,\"调拨,退款\"\"冲突\"\"\",10,20,SUCCESS,2026-12-13 10:05:00", dataLine);
    }

    @Test
    void shouldThrowNotFoundWhenBatchHasNoRows() {
        when(experimentRunMapper.selectByBatch("missing")).thenReturn(List.of());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> exportService.exportCsv("missing"));

        assertTrue(exception.getMessage().contains("实验批次不存在"));
    }

    @Test
    void shouldRejectBlankBatch() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> exportService.exportCsv(" "));

        assertTrue(exception.getMessage().contains("批次号不能为空"));
        verify(experimentRunMapper, never()).selectByBatch(anyString());
    }

    private ExperimentRun run(Long taskId,
                              String taskName,
                              Long durationMs,
                              Long tokenCost,
                              String status,
                              LocalDateTime createdAt) {
        ExperimentRun run = new ExperimentRun();
        run.setTaskId(taskId);
        run.setTaskName(taskName);
        run.setDurationMs(durationMs);
        run.setTokenCost(tokenCost);
        run.setStatus(status);
        run.setCreatedAt(createdAt);
        return run;
    }
}
