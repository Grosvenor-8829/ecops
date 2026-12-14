package com.ecops.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.StockAdjustRequest;
import com.ecops.dto.StockFlowVO;
import com.ecops.dto.StockVO;
import com.ecops.entity.OperationLog;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.entity.Stock;
import com.ecops.entity.StockFlow;
import com.ecops.mapper.OperationLogMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import com.ecops.mapper.StockFlowMapper;
import com.ecops.mapper.StockMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

/**
 * 后台库存管理服务：库存列表/预警、人工调整、流水查询。
 */
@Service
public class StockService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int DEFAULT_LOW_STOCK_THRESHOLD = 10;
    private static final int REASON_MAX_LENGTH = 200;
    /** 后台人工调整无订单号，stock_flow.order_no 非空，使用固定占位标识 */
    private static final String ADJUST_PLACEHOLDER_ORDER_NO = "ADJUST";

    private final StockMapper stockMapper;
    private final StockFlowMapper stockFlowMapper;
    private final SkuMapper skuMapper;
    private final SpuMapper spuMapper;
    private final OperationLogMapper operationLogMapper;

    public StockService(StockMapper stockMapper,
                        StockFlowMapper stockFlowMapper,
                        SkuMapper skuMapper,
                        SpuMapper spuMapper,
                        OperationLogMapper operationLogMapper) {
        this.stockMapper = stockMapper;
        this.stockFlowMapper = stockFlowMapper;
        this.skuMapper = skuMapper;
        this.spuMapper = spuMapper;
        this.operationLogMapper = operationLogMapper;
    }

    /**
     * 分页查询库存列表。低库存阈值默认 10，可通过 threshold 覆盖。
     *
     * @param pageNum   页码，从 1 开始
     * @param pageSize  每页条数
     * @param skuId     按 SKU 过滤，可选
     * @param lowStock  低库存筛选：true 仅预警，false 仅非预警，空则不过滤
     * @param threshold 低库存阈值，空则默认 10
     */
    public PageResult<StockVO> pageStocks(long pageNum, long pageSize, Long skuId,
                                          Boolean lowStock, Integer threshold) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);
        int safeThreshold = resolveThreshold(threshold);

        Page<StockVO> page = stockMapper.selectStockPage(
                new Page<>(safePageNum, safePageSize), skuId, lowStock, safeThreshold);
        for (StockVO vo : page.getRecords()) {
            vo.setLowStock(vo.getAvailableQty() != null && vo.getAvailableQty() <= safeThreshold);
        }
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 分页查询指定 SKU 的库存流水，按时间倒序。
     */
    public PageResult<StockFlowVO> pageFlows(Long skuId, long pageNum, long pageSize) {
        requireSku(skuId);
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);

        Page<StockFlow> page = stockFlowMapper.selectPage(
                new Page<>(safePageNum, safePageSize),
                new LambdaQueryWrapper<StockFlow>()
                        .eq(StockFlow::getSkuId, skuId)
                        .eq(StockFlow::getIsDeleted, 0)
                        .orderByDesc(StockFlow::getCreatedAt)
                        .orderByDesc(StockFlow::getId));
        List<StockFlowVO> records = page.getRecords().stream().map(this::toFlowVO).toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 人工调整库存：写 stock_flow（biz_type=ADJUST）与 operation_log，使用乐观锁更新库存。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockVO adjustStock(StockAdjustRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Long skuId = request.getSkuId();
        Integer delta = request.getDelta();
        String reason = requireReason(request.getReason());
        if (skuId == null) {
            throw new IllegalArgumentException("skuId 不能为空");
        }
        if (delta == null || delta == 0) {
            throw new IllegalArgumentException("调整数量 delta 不能为空且不能为 0");
        }
        Sku sku = requireSku(skuId);

        Stock stock = stockMapper.selectOne(new LambdaQueryWrapper<Stock>()
                .eq(Stock::getSkuId, skuId)
                .eq(Stock::getIsDeleted, 0));
        if (stock == null) {
            throw new ResourceNotFoundException("库存记录不存在：skuId=" + skuId);
        }
        int beforeQty = stock.getAvailableQty();
        long afterQtyLong = (long) beforeQty + delta;
        if (afterQtyLong < 0 || afterQtyLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("调整后可用库存不合法：当前=" + beforeQty
                    + "，调整=" + delta);
        }
        int afterQty = (int) afterQtyLong;

        int updated = stockMapper.adjustStock(stock.getId(), delta, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存已被并发修改，请重试");
        }

        StockFlow flow = new StockFlow();
        flow.setSkuId(skuId);
        flow.setOrderNo(ADJUST_PLACEHOLDER_ORDER_NO);
        flow.setBizType(StockFlow.BIZ_ADJUST);
        flow.setChangeQty(delta);
        flow.setBeforeQty(beforeQty);
        flow.setAfterQty(afterQty);
        flow.setIsDeleted(0);
        stockFlowMapper.insert(flow);

        saveOperationLog(skuId, delta, reason, beforeQty, afterQty);

        Stock latest = stockMapper.selectById(stock.getId());
        Spu spu = sku.getSpuId() == null ? null : spuMapper.selectById(sku.getSpuId());
        StockVO vo = toStockVO(latest, sku, spu);
        vo.setLowStock(latest.getAvailableQty() != null
                && latest.getAvailableQty() <= DEFAULT_LOW_STOCK_THRESHOLD);
        return vo;
    }

    private int resolveThreshold(Integer threshold) {
        if (threshold == null) {
            return DEFAULT_LOW_STOCK_THRESHOLD;
        }
        if (threshold < 0) {
            throw new IllegalArgumentException("低库存阈值不能小于 0");
        }
        return threshold;
    }

    private Sku requireSku(Long skuId) {
        if (skuId == null) {
            throw new IllegalArgumentException("skuId 不能为空");
        }
        Sku sku = skuMapper.selectById(skuId);
        if (sku == null || Integer.valueOf(1).equals(sku.getIsDeleted())) {
            throw new ResourceNotFoundException("SKU不存在：" + skuId);
        }
        return sku;
    }

    private String requireReason(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("调整原因不能为空");
        }
        String trimmed = reason.trim();
        if (trimmed.length() > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("调整原因长度不能超过" + REASON_MAX_LENGTH);
        }
        return trimmed;
    }

    private void saveOperationLog(Long skuId, int delta, String reason, int beforeQty, int afterQty) {
        OperationLog log = new OperationLog();
        log.setModule("STOCK");
        log.setAction("ADJUST");
        log.setBizId(String.valueOf(skuId));
        log.setDetail("调整库存 skuId=" + skuId + ", delta=" + delta
                + ", beforeQty=" + beforeQty + ", afterQty=" + afterQty
                + ", reason=" + reason);
        fillOperator(log);
        operationLogMapper.insert(log);
    }

    private void fillOperator(OperationLog log) {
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
            // 获取请求IP失败不影响库存调整
        }
    }

    private StockVO toStockVO(Stock stock, Sku sku, Spu spu) {
        StockVO vo = new StockVO();
        vo.setId(stock.getId());
        vo.setSkuId(stock.getSkuId());
        vo.setSpuId(sku.getSpuId());
        vo.setSpuName(spu == null ? null : spu.getSpuName());
        vo.setSkuCode(sku.getSkuCode());
        vo.setSkuName(sku.getSkuName());
        vo.setSpecName(sku.getSpecName());
        vo.setAvailableQty(stock.getAvailableQty());
        vo.setLockedQty(stock.getLockedQty());
        vo.setVersion(stock.getVersion());
        vo.setUpdatedAt(stock.getUpdatedAt());
        return vo;
    }

    private StockFlowVO toFlowVO(StockFlow flow) {
        StockFlowVO vo = new StockFlowVO();
        vo.setId(flow.getId());
        vo.setSkuId(flow.getSkuId());
        vo.setOrderNo(flow.getOrderNo());
        vo.setBizType(flow.getBizType());
        vo.setChangeQty(flow.getChangeQty());
        vo.setBeforeQty(flow.getBeforeQty());
        vo.setAfterQty(flow.getAfterQty());
        vo.setCreatedAt(flow.getCreatedAt());
        return vo;
    }
}
