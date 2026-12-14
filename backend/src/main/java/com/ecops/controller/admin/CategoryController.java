package com.ecops.controller.admin;

import com.ecops.common.result.Result;
import com.ecops.dto.CategoryRequest;
import com.ecops.dto.CategoryVO;
import com.ecops.service.CategoryService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 后台商品分类管理接口。
 */
@RestController
@RequestMapping("/api/admin/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /**
     * 分类列表。
     */
    @GetMapping
    public Result<List<CategoryVO>> list() {
        return Result.success(categoryService.listCategories());
    }

    /**
     * 新增分类。
     */
    @PostMapping
    public Result<Long> create(@RequestBody CategoryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(categoryService.createCategory(request));
    }

    /**
     * 编辑分类。
     */
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody CategoryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        categoryService.updateCategory(id, request);
        return Result.success();
    }

    /**
     * 软删除分类。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        categoryService.deleteCategory(id);
        return Result.success();
    }
}
