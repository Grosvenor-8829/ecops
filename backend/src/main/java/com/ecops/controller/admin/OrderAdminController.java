package com.ecops.controller.admin;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.OrderDetailVO;
import com.ecops.dto.OrderVO;
import com.ecops.service.AdminOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台订单管理接口：列表、详情、发货、取消。
 */
@RestController
@RequestMapping("/api/admin/orders")
public class OrderAdminController {

    private final AdminOrderService adminOrderService;

    public OrderAdminController(AdminOrderService adminOrderService) {
        this.adminOrderService = adminOrderService;
    }

    /**
     * 分页查询订单，支持状态与订单号筛选。
     */
    @GetMapping
    public Result<PageResult<OrderVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String orderNo) {
        return Result.success(adminOrderService.pageOrders(pageNum, pageSize, status, orderNo));
    }

    /**
     * 订单详情：订单、明细、支付、物流、异常摘要。
     */
    @GetMapping("/{id}")
    public Result<OrderDetailVO> detail(@PathVariable Long id) {
        return Result.success(adminOrderService.getOrderDetail(id));
    }

    /**
     * 发货：仅状态 20 可发货。
     */
    @PostMapping("/{id}/ship")
    public Result<OrderDetailVO> ship(@PathVariable Long id) {
        return Result.success(adminOrderService.shipOrder(id));
    }

    /**
     * 取消订单：仅状态 10/20 可取消。
     */
    @PostMapping("/{id}/cancel")
    public Result<OrderDetailVO> cancel(@PathVariable Long id) {
        return Result.success(adminOrderService.cancelOrder(id));
    }

    /**
     * E1 演示开关：模拟支付成功但库存扣减失败（仅 ADMIN/OPERATOR）。
     */
    @PostMapping("/{id}/simulate-deduct-fail")
    public Result<OrderDetailVO> simulateDeductFail(@PathVariable Long id) {
        return Result.success(adminOrderService.simulateDeductFail(id));
    }
}
