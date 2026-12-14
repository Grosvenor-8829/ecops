package com.ecops.controller.admin;

import com.ecops.common.result.Result;
import com.ecops.dto.CouponIssueRequest;
import com.ecops.dto.CouponTemplateRequest;
import com.ecops.dto.CouponTemplateVO;
import com.ecops.service.CouponService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 后台优惠券管理接口：模板查询/新增、发券。
 */
@RestController
@RequestMapping("/api/admin")
public class CouponAdminController {

    private final CouponService couponService;

    public CouponAdminController(CouponService couponService) {
        this.couponService = couponService;
    }

    /**
     * 优惠券模板列表。
     */
    @GetMapping("/coupon-templates")
    public Result<List<CouponTemplateVO>> listTemplates() {
        return Result.success(couponService.listTemplates());
    }

    /**
     * 新增优惠券模板。
     */
    @PostMapping("/coupon-templates")
    public Result<Long> createTemplate(@RequestBody CouponTemplateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(couponService.createTemplate(request));
    }

    /**
     * 人工发券。
     */
    @PostMapping("/coupons/issue")
    public Result<Long> issue(@RequestBody CouponIssueRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(couponService.issueCoupon(request));
    }
}
