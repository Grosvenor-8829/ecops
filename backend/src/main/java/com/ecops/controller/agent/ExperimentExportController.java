package com.ecops.controller.agent;

import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.exception.ForbiddenException;
import com.ecops.service.agent.ExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 实验数据导出接口。
 */
@RestController
@RequestMapping("/api/agent/experiments")
public class ExperimentExportController {

    private final ExportService exportService;

    public ExperimentExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    /**
     * 导出指定实验批次的 CSV 数据。
     * <p>成功时返回 {@code text/csv}；批次不存在由全局异常处理器返回 404 JSON，
     * 已登录但非 ADMIN 角色返回 403 JSON，错误响应体不会走 CSV 格式。</p>
     */
    @GetMapping("/{batch}/export")
    public ResponseEntity<byte[]> export(@PathVariable String batch) {
        checkExportPermission();
        String csv = exportService.exportCsv(batch);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"experiment_" + safeFilename(batch) + ".csv\"");
        return new ResponseEntity<>(csv.getBytes(StandardCharsets.UTF_8), headers, HttpStatus.OK);
    }

    /**
     * 防止批次号中的引号/换行破坏响应头。
     */
    private String safeFilename(String batch) {
        return batch.replaceAll("[\\r\\n\"\\\\/]", "_");
    }

    /**
     * 演示环境无登录态时允许导出；已登录用户必须具备 ADMIN 角色。
     */
    private void checkExportPermission() {
        if (!StpUtil.isLogin()) {
            return;
        }
        if (!StpUtil.hasRole("ADMIN")) {
            throw new ForbiddenException("无权限导出实验数据");
        }
    }
}
