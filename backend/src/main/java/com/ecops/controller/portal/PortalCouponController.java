package com.ecops.controller.portal;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.result.Result;
import com.ecops.dto.UserCouponVO;
import com.ecops.service.CouponService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 前台优惠券接口。
 */
@RestController
@RequestMapping("/api/portal/coupons")
public class PortalCouponController {

    /** 测试阶段无登录态时的 mock 用户ID（与下单接口保持一致） */
    private static final Long MOCK_USER_ID = 1L;

    private final CouponService couponService;

    public PortalCouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    /**
     * 当前用户的优惠券列表。
     */
    @GetMapping("/my")
    public Result<List<UserCouponVO>> myCoupons() {
        return Result.success(couponService.listMyCoupons(currentUserId()));
    }

    private Long currentUserId() {
        try {
            return StpUtil.getLoginIdAsLong();
        } catch (NotLoginException e) {
            return MOCK_USER_ID;
        }
    }
}
