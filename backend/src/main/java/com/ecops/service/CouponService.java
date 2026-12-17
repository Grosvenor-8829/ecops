package com.ecops.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.dto.CouponIssueRequest;
import com.ecops.dto.CouponTemplateRequest;
import com.ecops.dto.CouponTemplateVO;
import com.ecops.dto.UserCouponVO;
import com.ecops.entity.CouponTemplate;
import com.ecops.entity.OperationLog;
import com.ecops.entity.UserCoupon;
import com.ecops.entity.UserMessage;
import com.ecops.mapper.CouponTemplateMapper;
import com.ecops.mapper.OperationLogMapper;
import com.ecops.mapper.UserCouponMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 优惠券最小闭环服务：模板查询/新增、人工发券、用户优惠券查询。
 */
@Service
public class CouponService {

    private static final int NAME_MAX_LENGTH = 100;
    private static final Set<String> ALLOWED_SOURCES = Set.of(
            UserCoupon.SOURCE_MANUAL, UserCoupon.SOURCE_AGENT_COMPENSATION);

    private final CouponTemplateMapper couponTemplateMapper;
    private final UserCouponMapper userCouponMapper;
    private final OperationLogMapper operationLogMapper;
    private final UserMessageService userMessageService;

    public CouponService(CouponTemplateMapper couponTemplateMapper,
                         UserCouponMapper userCouponMapper,
                         OperationLogMapper operationLogMapper,
                         UserMessageService userMessageService) {
        this.couponTemplateMapper = couponTemplateMapper;
        this.userCouponMapper = userCouponMapper;
        this.operationLogMapper = operationLogMapper;
        this.userMessageService = userMessageService;
    }

    /**
     * 查询全部未删除优惠券模板，按 id 升序。
     */
    public List<CouponTemplateVO> listTemplates() {
        List<CouponTemplate> templates = couponTemplateMapper.selectList(
                new LambdaQueryWrapper<CouponTemplate>()
                        .eq(CouponTemplate::getIsDeleted, 0)
                        .orderByAsc(CouponTemplate::getId));
        return templates.stream().map(this::toTemplateVO).toList();
    }

    /**
     * 新增优惠券模板，初始已发行数量为 0。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createTemplate(CouponTemplateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String name = requireName(request.getName());
        BigDecimal amount = requireAmount(request.getAmount());
        BigDecimal threshold = request.getThreshold() == null ? BigDecimal.ZERO : request.getThreshold();
        if (threshold.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("使用门槛金额不能小于 0");
        }
        Integer totalQty = request.getTotalQty();
        if (totalQty == null || totalQty <= 0) {
            throw new IllegalArgumentException("发行总量必须大于 0");
        }
        int status = request.getStatus() == null
                ? CouponTemplate.STATUS_ENABLED : request.getStatus();
        if (status != CouponTemplate.STATUS_ENABLED && status != CouponTemplate.STATUS_DISABLED) {
            throw new IllegalArgumentException("优惠券模板状态只能为 0 或 1");
        }

        CouponTemplate template = new CouponTemplate();
        template.setName(name);
        template.setAmount(amount);
        template.setThreshold(threshold);
        template.setTotalQty(totalQty);
        template.setIssuedQty(0);
        template.setStatus(status);
        template.setIsDeleted(0);
        couponTemplateMapper.insert(template);
        return template.getId();
    }

    /**
     * 发券：校验模板可用与发行量，写入 user_coupon，原子更新 issued_qty，并写操作审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long issueCoupon(CouponIssueRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Long userId = request.getUserId();
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("userId 不合法");
        }
        Long templateId = request.getCouponTemplateId();
        if (templateId == null) {
            throw new IllegalArgumentException("couponTemplateId 不能为空");
        }
        String source = resolveSource(request.getSource());

        CouponTemplate template = couponTemplateMapper.selectById(templateId);
        if (template == null || Integer.valueOf(1).equals(template.getIsDeleted())) {
            throw new ResourceNotFoundException("优惠券模板不存在：" + templateId);
        }
        if (!Integer.valueOf(CouponTemplate.STATUS_ENABLED).equals(template.getStatus())) {
            throw new IllegalArgumentException("优惠券模板已禁用，无法发券");
        }
        Integer totalQty = template.getTotalQty();
        Integer issuedQty = template.getIssuedQty();
        if (totalQty == null || issuedQty == null || issuedQty >= totalQty) {
            throw new IllegalArgumentException("优惠券发行量已用完");
        }
        int updated = couponTemplateMapper.incrementIssuedQty(templateId);
        if (updated != 1) {
            throw new IllegalArgumentException("优惠券模板已禁用或发行量已用完");
        }

        LocalDateTime now = LocalDateTime.now();
        UserCoupon userCoupon = new UserCoupon();
        userCoupon.setUserId(userId);
        userCoupon.setCouponTemplateId(templateId);
        userCoupon.setStatus(UserCoupon.STATUS_UNUSED);
        userCoupon.setSource(source);
        userCoupon.setReceivedAt(now);
        userCoupon.setIsDeleted(0);
        userCouponMapper.insert(userCoupon);

        saveIssueLog(userCoupon.getId(), userId, templateId, template.getName(), source);
        userMessageService.sendMessage(userId, UserMessage.TYPE_COUPON, "收到优惠券",
                "您收到一张「" + template.getName() + "」优惠券，可在我的优惠券中查看使用。",
                "COUPON", String.valueOf(userCoupon.getId()), "/portal/coupons");
        return userCoupon.getId();
    }

    /**
     * 查询指定用户的优惠券列表（未删除），按领取时间/id 倒序。
     */
    public List<UserCouponVO> listMyCoupons(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId 不能为空");
        }
        List<UserCoupon> coupons = userCouponMapper.selectList(
                new LambdaQueryWrapper<UserCoupon>()
                        .eq(UserCoupon::getUserId, userId)
                        .eq(UserCoupon::getIsDeleted, 0)
                        .orderByDesc(UserCoupon::getReceivedAt)
                        .orderByDesc(UserCoupon::getId));
        Map<Long, CouponTemplate> templateMap = loadTemplates(coupons);
        return coupons.stream()
                .map(coupon -> toUserCouponVO(coupon, templateMap.get(coupon.getCouponTemplateId())))
                .toList();
    }

    private String resolveSource(String source) {
        if (source == null || source.trim().isEmpty()) {
            return UserCoupon.SOURCE_MANUAL;
        }
        String normalized = source.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_SOURCES.contains(normalized)) {
            throw new IllegalArgumentException("source 只能为 AGENT_COMPENSATION 或 MANUAL");
        }
        return normalized;
    }

    private String requireName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("优惠券名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.length() > NAME_MAX_LENGTH) {
            throw new IllegalArgumentException("优惠券名称长度不能超过" + NAME_MAX_LENGTH);
        }
        return trimmed;
    }

    private BigDecimal requireAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("优惠金额不能为空");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("优惠金额必须大于 0");
        }
        return amount;
    }

    private void saveIssueLog(Long userCouponId, Long userId, Long templateId,
                              String templateName, String source) {
        OperationLog log = new OperationLog();
        log.setModule("COUPON");
        log.setAction("ISSUE");
        log.setBizId(String.valueOf(userCouponId));
        log.setDetail("发放优惠券 userCouponId=" + userCouponId
                + ", userId=" + userId
                + ", couponTemplateId=" + templateId
                + ", templateName=" + templateName
                + ", source=" + source);
        fillOperatorAndIp(log);
        operationLogMapper.insert(log);
    }

    private void fillOperatorAndIp(OperationLog log) {
        try {
            if (StpUtil.isLogin()) {
                Object loginId = StpUtil.getLoginId();
                if (loginId != null) {
                    String text = String.valueOf(loginId);
                    log.setUsername(text);
                    try {
                        log.setUserId(Long.valueOf(text));
                    } catch (NumberFormatException ignored) {
                        // 非数字登录标识仅记录用户名
                    }
                }
            }
        } catch (Exception ignored) {
            // 无登录上下文时仅记录业务操作日志
        }
        try {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                log.setIp(request.getRemoteAddr());
            }
        } catch (Exception ignored) {
            // 获取请求IP失败不影响发券
        }
    }

    private Map<Long, CouponTemplate> loadTemplates(List<UserCoupon> coupons) {
        Set<Long> templateIds = coupons.stream()
                .map(UserCoupon::getCouponTemplateId)
                .collect(Collectors.toSet());
        if (templateIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, CouponTemplate> map = new HashMap<>();
        for (CouponTemplate template : couponTemplateMapper.selectBatchIds(templateIds)) {
            map.put(template.getId(), template);
        }
        return map;
    }

    private CouponTemplateVO toTemplateVO(CouponTemplate template) {
        CouponTemplateVO vo = new CouponTemplateVO();
        vo.setId(template.getId());
        vo.setName(template.getName());
        vo.setAmount(template.getAmount());
        vo.setThreshold(template.getThreshold());
        vo.setTotalQty(template.getTotalQty());
        vo.setIssuedQty(template.getIssuedQty());
        int total = template.getTotalQty() == null ? 0 : template.getTotalQty();
        int issued = template.getIssuedQty() == null ? 0 : template.getIssuedQty();
        vo.setRemainingQty(Math.max(total - issued, 0));
        vo.setStatus(template.getStatus());
        vo.setCreatedAt(template.getCreatedAt());
        vo.setUpdatedAt(template.getUpdatedAt());
        return vo;
    }

    private UserCouponVO toUserCouponVO(UserCoupon coupon, CouponTemplate template) {
        UserCouponVO vo = new UserCouponVO();
        vo.setId(coupon.getId());
        vo.setUserId(coupon.getUserId());
        vo.setCouponTemplateId(coupon.getCouponTemplateId());
        if (template != null) {
            vo.setCouponName(template.getName());
            vo.setAmount(template.getAmount());
            vo.setThreshold(template.getThreshold());
        }
        vo.setStatus(coupon.getStatus());
        vo.setSource(coupon.getSource());
        vo.setReceivedAt(coupon.getReceivedAt());
        vo.setUsedAt(coupon.getUsedAt());
        vo.setCreatedAt(coupon.getCreatedAt());
        return vo;
    }
}
