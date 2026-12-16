package com.ecops.controller.portal;

import com.ecops.common.result.Result;
import com.ecops.dto.PortalCategoryVO;
import com.ecops.service.PortalCategoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 前台分类接口（游客可访问，只读，已加入 Sa-Token 白名单）。
 */
@RestController
@RequestMapping("/api/portal/categories")
public class PortalCategoryController {

    private final PortalCategoryService portalCategoryService;

    public PortalCategoryController(PortalCategoryService portalCategoryService) {
        this.portalCategoryService = portalCategoryService;
    }

    @GetMapping
    public Result<List<PortalCategoryVO>> list() {
        return Result.success(portalCategoryService.listCategories());
    }
}
