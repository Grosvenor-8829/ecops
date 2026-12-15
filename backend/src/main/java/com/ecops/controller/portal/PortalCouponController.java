package com.ecops.controller.portal;

import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.result.Result;
import com.ecops.dto.UserCouponVO;
import com.ecops.service.CouponService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 前台优惠券接口（需登录，用户 ID 从 Sa-Token 获取）。
 */
@RestController
@RequestMapping("/api/portal/coupons")
public class PortalCouponController {

    private final CouponService couponService;

    public PortalCouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    /**
     * 当前用户的优惠券列表。
     */
    @GetMapping("/my")
    public Result<List<UserCouponVO>> myCoupons() {
        return Result.success(couponService.listMyCoupons(StpUtil.getLoginIdAsLong()));
    }
}
