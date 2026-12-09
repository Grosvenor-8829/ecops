package com.ecops.controller;

import com.ecops.common.result.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用接口。
 */
@RestController
@RequestMapping("/api/common")
public class CommonController {

    /**
     * 健康检查。
     */
    @GetMapping("/health")
    public Result<String> health() {
        return Result.success("ok");
    }
}
