package com.ecops.service.agent;

import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.entity.ExperimentRun;
import com.ecops.mapper.ExperimentRunMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 实验数据 CSV 导出服务。
 *
 * <p>表头固定为
 * {@code task_id,task_name,duration_ms,token_cost,status,created_at}，
 * 字段缺失以空字符串占位；含逗号、引号或换行的字段按 CSV 规则加引号转义。</p>
 */
@Service
public class ExportService {

    /** CSV 表头，顺序不可变 */
    public static final String CSV_HEADER =
            "task_id,task_name,duration_ms,token_cost,status,created_at";

    private static final String LINE_SEPARATOR = "\r\n";
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ExperimentRunMapper experimentRunMapper;

    public ExportService(ExperimentRunMapper experimentRunMapper) {
        this.experimentRunMapper = experimentRunMapper;
    }

    /**
     * 按实验批次导出 CSV 文本。
     *
     * @param batch 实验批次号
     * @return 含表头与数据行的 CSV 文本（UTF-8 编码由调用方完成）
     * @throws ResourceNotFoundException 批次不存在或批次下无记录
     */
    public String exportCsv(String batch) {
        if (batch == null || batch.isBlank()) {
            throw new IllegalArgumentException("批次号不能为空");
        }
        List<ExperimentRun> runs = experimentRunMapper.selectByBatch(batch.trim());
        if (runs == null || runs.isEmpty()) {
            throw new ResourceNotFoundException("实验批次不存在: " + batch);
        }

        StringBuilder csv = new StringBuilder(CSV_HEADER).append(LINE_SEPARATOR);
        for (ExperimentRun run : runs) {
            csv.append(csvValue(run.getTaskId())).append(',')
                    .append(csvValue(run.getTaskName())).append(',')
                    .append(csvValue(run.getDurationMs())).append(',')
                    .append(csvValue(run.getTokenCost())).append(',')
                    .append(csvValue(run.getStatus())).append(',')
                    .append(csvValue(formatTime(run.getCreatedAt())))
                    .append(LINE_SEPARATOR);
        }
        return csv.toString();
    }

    private String formatTime(LocalDateTime time) {
        return time == null ? null : time.format(TIME_FORMATTER);
    }

    /**
     * 空值输出空字符串；含分隔符/引号/换行的字段按 RFC 4180 加引号并转义。
     */
    private String csvValue(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        boolean needQuote = text.indexOf(',') >= 0
                || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0;
        if (!needQuote) {
            return text;
        }
        return '"' + text.replace("\"", "\"\"") + '"';
    }
}
