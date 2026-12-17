package com.ecops.controller.portal;

import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.result.Result;
import com.ecops.dto.CartItemRequest;
import com.ecops.dto.CartItemVO;
import com.ecops.service.CartService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 前台购物车接口（需登录，用户 ID 从 Sa-Token 获取，仅可操作本人购物车）。
 */
@RestController
@RequestMapping("/api/portal/cart")
public class PortalCartController {

    private final CartService cartService;

    public PortalCartController(CartService cartService) {
        this.cartService = cartService;
    }

    /**
     * 当前用户购物车列表。
     */
    @GetMapping
    public Result<List<CartItemVO>> list() {
        return Result.success(cartService.listCart(currentUserId()));
    }

    /**
     * 加入购物车（同 SKU 累加数量，单条上限 99）。
     */
    @PostMapping("/items")
    public Result<Long> add(@RequestBody CartItemRequest request) {
        return Result.success(cartService.addItem(currentUserId(), request));
    }

    /**
     * 修改购物车条目数量。
     */
    @PutMapping("/items/{id}")
    public Result<Void> updateQuantity(@PathVariable Long id,
                                       @RequestBody CartItemRequest request) {
        cartService.updateQuantity(currentUserId(), id, request);
        return Result.success();
    }

    /**
     * 删除单个购物车条目。
     */
    @DeleteMapping("/items/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        cartService.deleteItem(currentUserId(), id);
        return Result.success();
    }

    /**
     * 批量删除购物车条目：ids=1,2,3。
     */
    @DeleteMapping("/items")
    public Result<Void> deleteBatch(@RequestParam(value = "ids", required = false) List<Long> ids) {
        cartService.deleteItems(currentUserId(), ids);
        return Result.success();
    }

    private Long currentUserId() {
        return StpUtil.getLoginIdAsLong();
    }
}
