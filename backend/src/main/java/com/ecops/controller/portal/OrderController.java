package com.ecops.controller.portal;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.result.Result;
import com.ecops.dto.OrderCreateRequest;
import com.ecops.service.OrderService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前台订单接口。
 */
@RestController
@RequestMapping("/api/portal/orders")
public class OrderController {

    /** 测试阶段无登录态时的 mock 用户ID */
    private static final Long MOCK_USER_ID = 1L;

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * 下单。
     */
    @PostMapping
    public Result<Long> create(@RequestBody OrderCreateRequest request) {
        return Result.success(orderService.createOrder(currentUserId(), request));
    }

    private Long currentUserId() {
        try {
            return StpUtil.getLoginIdAsLong();
        } catch (NotLoginException e) {
            return MOCK_USER_ID;
        }
    }
}
