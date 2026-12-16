package com.ecops.controller.portal;

import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.OrderCreateRequest;
import com.ecops.dto.OrderVO;
import com.ecops.service.OrderService;
import com.ecops.service.PortalOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前台订单接口（需登录，用户 ID 从 Sa-Token 获取）。
 */
@RestController
@RequestMapping("/api/portal/orders")
public class OrderController {

    private final OrderService orderService;
    private final PortalOrderService portalOrderService;

    public OrderController(OrderService orderService, PortalOrderService portalOrderService) {
        this.orderService = orderService;
        this.portalOrderService = portalOrderService;
    }

    /**
     * 下单。
     */
    @PostMapping
    public Result<Long> create(@RequestBody OrderCreateRequest request) {
        return Result.success(orderService.createOrder(currentUserId(), request));
    }

    /**
     * Mock 支付：默认支付成功并扣减库存。
     */
    @PostMapping("/{id}/pay")
    public Result<Void> pay(@PathVariable Long id) {
        portalOrderService.payOrder(currentUserId(), id);
        return Result.success();
    }

    /**
     * 我的订单分页。
     */
    @GetMapping("/my")
    public Result<PageResult<OrderVO>> myOrders(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) Integer status) {
        return Result.success(portalOrderService.pageMyOrders(
                currentUserId(), pageNum, pageSize, status));
    }

    private Long currentUserId() {
        return StpUtil.getLoginIdAsLong();
    }
}
