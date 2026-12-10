package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.entity.Stock;
import com.ecops.entity.StockFlow;
import com.ecops.mapper.StockFlowMapper;
import com.ecops.mapper.StockMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订单库存三段式服务。
 * <p>下单预占（LOCK）→ 支付成功扣减（DEDUCT）→ 支付失败/超时释放（RELEASE）。
 * 每段操作均：</p>
 * <ul>
 *     <li>使用 {@code stock.version} 条件更新实现乐观锁；</li>
 *     <li>同步写入一条 {@code stock_flow} 流水；</li>
 *     <li>流水的 {@code before_qty/after_qty} 记录可用库存变更前后值。</li>
 * </ul>
 */
@Service
public class OrderService {

    private final StockMapper stockMapper;
    private final StockFlowMapper stockFlowMapper;

    public OrderService(StockMapper stockMapper, StockFlowMapper stockFlowMapper) {
        this.stockMapper = stockMapper;
        this.stockFlowMapper = stockFlowMapper;
    }

    /**
     * 第一段：下单预占。
     *
     * @param orderNo  订单号
     * @param skuId    商品SKU ID
     * @param quantity 购买数量
     */
    @Transactional(rollbackFor = Exception.class)
    public void lockStock(String orderNo, Long skuId, Integer quantity) {
        checkArgs(orderNo, skuId, quantity);
        Stock stock = requireStock(skuId);
        int beforeQty = stock.getAvailableQty();
        if (beforeQty < quantity) {
            throw new IllegalArgumentException("库存不足：skuId=" + skuId
                    + "，可用=" + beforeQty + "，需要=" + quantity);
        }

        int updated = stockMapper.lockStock(stock.getId(), quantity, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存预占失败：库存已被并发修改，请重试");
        }

        saveFlow(orderNo, skuId, StockFlow.BIZ_LOCK, quantity, beforeQty, beforeQty - quantity);
    }

    /**
     * 第二段：支付成功真实扣减。
     * <p>扣减失败即为 E1 异常触发场景。</p>
     *
     * @param orderNo  订单号
     * @param skuId    商品SKU ID
     * @param quantity 扣减数量
     */
    @Transactional(rollbackFor = Exception.class)
    public void deductStock(String orderNo, Long skuId, Integer quantity) {
        checkArgs(orderNo, skuId, quantity);
        Stock stock = requireStock(skuId);
        if (stock.getLockedQty() < quantity) {
            throw new IllegalArgumentException("预占库存不足：skuId=" + skuId
                    + "，预占=" + stock.getLockedQty() + "，需要=" + quantity);
        }

        int beforeQty = stock.getAvailableQty();
        int updated = stockMapper.deductStock(stock.getId(), quantity, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存扣减失败：库存已被并发修改，请重试");
        }

        // 扣减阶段可用库存不变，before_qty 与 after_qty 相同
        saveFlow(orderNo, skuId, StockFlow.BIZ_DEDUCT, quantity, beforeQty, beforeQty);
    }

    /**
     * 第三段：支付失败/超时释放预占。
     *
     * @param orderNo  订单号
     * @param skuId    商品SKU ID
     * @param quantity 释放数量
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseStock(String orderNo, Long skuId, Integer quantity) {
        checkArgs(orderNo, skuId, quantity);
        Stock stock = requireStock(skuId);
        if (stock.getLockedQty() < quantity) {
            throw new IllegalArgumentException("预占库存不足：skuId=" + skuId
                    + "，预占=" + stock.getLockedQty() + "，需要=" + quantity);
        }

        int beforeQty = stock.getAvailableQty();
        int updated = stockMapper.releaseStock(stock.getId(), quantity, stock.getVersion());
        if (updated != 1) {
            throw new IllegalStateException("库存释放失败：库存已被并发修改，请重试");
        }

        saveFlow(orderNo, skuId, StockFlow.BIZ_RELEASE, quantity, beforeQty, beforeQty + quantity);
    }

    private Stock requireStock(Long skuId) {
        Stock stock = stockMapper.selectOne(new LambdaQueryWrapper<Stock>()
                .eq(Stock::getSkuId, skuId)
                .eq(Stock::getIsDeleted, 0));
        if (stock == null) {
            throw new IllegalArgumentException("库存记录不存在：skuId=" + skuId);
        }
        return stock;
    }

    private void saveFlow(String orderNo, Long skuId, String bizType,
                          Integer quantity, Integer beforeQty, Integer afterQty) {
        StockFlow flow = new StockFlow();
        flow.setOrderNo(orderNo);
        flow.setSkuId(skuId);
        flow.setBizType(bizType);
        flow.setChangeQty(quantity);
        flow.setBeforeQty(beforeQty);
        flow.setAfterQty(afterQty);
        stockFlowMapper.insert(flow);
    }

    private void checkArgs(String orderNo, Long skuId, Integer quantity) {
        if (orderNo == null || orderNo.isBlank()) {
            throw new IllegalArgumentException("订单号不能为空");
        }
        if (skuId == null) {
            throw new IllegalArgumentException("skuId 不能为空");
        }
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("购买数量必须大于 0");
        }
    }
}
