package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.dto.CartItemRequest;
import com.ecops.dto.CartItemVO;
import com.ecops.entity.CartItem;
import com.ecops.entity.Category;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.entity.Stock;
import com.ecops.mapper.CartItemMapper;
import com.ecops.mapper.CategoryMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import com.ecops.mapper.StockMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 前台购物车服务：按登录用户隔离，同一 SKU 在购物车内仅保留一条有效记录。
 */
@Service
public class CartService {

    private static final int MIN_QUANTITY = 1;
    private static final int MAX_QUANTITY = 99;

    private final CartItemMapper cartItemMapper;
    private final SkuMapper skuMapper;
    private final SpuMapper spuMapper;
    private final CategoryMapper categoryMapper;
    private final StockMapper stockMapper;

    public CartService(CartItemMapper cartItemMapper,
                       SkuMapper skuMapper,
                       SpuMapper spuMapper,
                       CategoryMapper categoryMapper,
                       StockMapper stockMapper) {
        this.cartItemMapper = cartItemMapper;
        this.skuMapper = skuMapper;
        this.spuMapper = spuMapper;
        this.categoryMapper = categoryMapper;
        this.stockMapper = stockMapper;
    }

    /**
     * 购物车列表：按最近更新倒序，附加当前 SKU/SPU 状态、价格、库存与小计。
     */
    public List<CartItemVO> listCart(Long userId) {
        validateUserId(userId);
        List<CartItem> cartItems = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getIsDeleted, 0)
                .orderByDesc(CartItem::getUpdatedAt)
                .orderByDesc(CartItem::getId));
        if (cartItems == null || cartItems.isEmpty()) {
            return List.of();
        }

        Set<Long> skuIds = cartItems.stream()
                .map(CartItem::getSkuId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, Sku> skuMap = new HashMap<>();
        if (!skuIds.isEmpty()) {
            for (Sku sku : skuMapper.selectBatchIds(skuIds)) {
                skuMap.put(sku.getId(), sku);
            }
        }
        Set<Long> spuIds = skuMap.values().stream()
                .map(Sku::getSpuId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, Spu> spuMap = new HashMap<>();
        if (!spuIds.isEmpty()) {
            for (Spu spu : spuMapper.selectBatchIds(spuIds)) {
                spuMap.put(spu.getId(), spu);
            }
        }
        Set<Long> categoryIds = spuMap.values().stream()
                .map(Spu::getCategoryId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, String> categoryNames = new HashMap<>();
        if (!categoryIds.isEmpty()) {
            for (Category category : categoryMapper.selectBatchIds(categoryIds)) {
                categoryNames.put(category.getId(), category.getName());
            }
        }
        Map<Long, Stock> stockMap = new HashMap<>();
        if (!skuIds.isEmpty()) {
            List<Stock> stocks = stockMapper.selectList(new LambdaQueryWrapper<Stock>()
                    .in(Stock::getSkuId, skuIds)
                    .eq(Stock::getIsDeleted, 0));
            if (stocks != null) {
                for (Stock stock : stocks) {
                    stockMap.put(stock.getSkuId(), stock);
                }
            }
        }

        return cartItems.stream()
                .map(item -> toVO(item, skuMap, spuMap, categoryNames, stockMap))
                .toList();
    }

    /**
     * 加入购物车：同 SKU 已存在时累加数量；单条数量上限 99。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long addItem(Long userId, CartItemRequest request) {
        validateUserId(userId);
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Long skuId = request.getSkuId();
        if (skuId == null) {
            throw new IllegalArgumentException("skuId 不能为空");
        }
        int quantity = request.getQuantity() == null ? 1 : request.getQuantity();
        validateQuantity(quantity);
        requireOnShelfSku(skuId);

        CartItem existing = cartItemMapper.selectOne(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getSkuId, skuId)
                .eq(CartItem::getIsDeleted, 0)
                .last("LIMIT 1"));
        if (existing != null) {
            int newQuantity = (existing.getQuantity() == null ? 0 : existing.getQuantity()) + quantity;
            if (newQuantity > MAX_QUANTITY) {
                throw new IllegalArgumentException("单个商品购买数量不能超过" + MAX_QUANTITY);
            }
            existing.setQuantity(newQuantity);
            existing.setUpdatedBy(userId);
            cartItemMapper.updateById(existing);
            return existing.getId();
        }

        CartItem item = new CartItem();
        item.setUserId(userId);
        item.setSkuId(skuId);
        item.setQuantity(quantity);
        item.setCreatedBy(userId);
        item.setUpdatedBy(userId);
        item.setIsDeleted(0);
        cartItemMapper.insert(item);
        return item.getId();
    }

    /**
     * 修改购物车条目数量（1~99），仅可修改本人条目。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateQuantity(Long userId, Long id, CartItemRequest request) {
        validateUserId(userId);
        if (request == null || request.getQuantity() == null) {
            throw new IllegalArgumentException("购买数量不能为空");
        }
        validateQuantity(request.getQuantity());
        CartItem item = requireOwnedItem(userId, id);
        requireOnShelfSku(item.getSkuId());
        item.setQuantity(request.getQuantity());
        item.setUpdatedBy(userId);
        cartItemMapper.updateById(item);
    }

    /**
     * 删除单个购物车条目（软删除）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Long userId, Long id) {
        validateUserId(userId);
        CartItem item = requireOwnedItem(userId, id);
        item.setIsDeleted(1);
        item.setUpdatedBy(userId);
        cartItemMapper.updateById(item);
    }

    /**
     * 批量删除购物车条目（软删除）；不属于当前用户的 ID 会被忽略。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteItems(Long userId, List<Long> ids) {
        validateUserId(userId);
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要删除的购物车条目");
        }
        Set<Long> idSet = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null) {
                idSet.add(id);
            }
        }
        if (idSet.isEmpty()) {
            throw new IllegalArgumentException("请选择要删除的购物车条目");
        }
        cartItemMapper.update(null, new LambdaUpdateWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getIsDeleted, 0)
                .in(CartItem::getId, idSet)
                .set(CartItem::getIsDeleted, 1)
                .set(CartItem::getUpdatedBy, userId));
    }

    /**
     * 下单成功后软删除指定购物车条目：要求所有 ID 均属于当前用户且未删除。
     */
    @Transactional(rollbackFor = Exception.class)
    public void removeSelectedItems(Long userId, List<Long> cartItemIds) {
        if (cartItemIds == null || cartItemIds.isEmpty()) {
            return;
        }
        validateUserId(userId);
        Set<Long> idSet = new LinkedHashSet<>();
        for (Long id : cartItemIds) {
            if (id == null) {
                throw new IllegalArgumentException("购物车条目ID不合法");
            }
            idSet.add(id);
        }
        List<CartItem> items = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getIsDeleted, 0)
                .in(CartItem::getId, idSet));
        if (items == null || items.size() != idSet.size()) {
            throw new IllegalArgumentException("购物车条目不存在或已失效");
        }
        cartItemMapper.update(null, new LambdaUpdateWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getIsDeleted, 0)
                .in(CartItem::getId, idSet)
                .set(CartItem::getIsDeleted, 1)
                .set(CartItem::getUpdatedBy, userId));
    }

    private CartItem requireOwnedItem(Long userId, Long id) {
        if (id == null) {
            throw new IllegalArgumentException("购物车条目ID不能为空");
        }
        CartItem item = cartItemMapper.selectOne(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getId, id)
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getIsDeleted, 0));
        if (item == null) {
            throw new ResourceNotFoundException("购物车条目不存在：" + id);
        }
        return item;
    }

    private void requireOnShelfSku(Long skuId) {
        if (skuId == null) {
            throw new IllegalArgumentException("skuId 不能为空");
        }
        Sku sku = skuMapper.selectById(skuId);
        if (sku == null || Integer.valueOf(1).equals(sku.getIsDeleted())) {
            throw new IllegalArgumentException("商品不存在：skuId=" + skuId);
        }
        if (!Integer.valueOf(Sku.STATUS_ON).equals(sku.getStatus())) {
            throw new IllegalArgumentException("商品SKU已下架：skuId=" + skuId);
        }
        Spu spu = sku.getSpuId() == null ? null : spuMapper.selectById(sku.getSpuId());
        if (spu == null || Integer.valueOf(1).equals(spu.getIsDeleted())
                || !Integer.valueOf(Spu.STATUS_ON).equals(spu.getStatus())) {
            throw new IllegalArgumentException("商品已下架：skuId=" + skuId);
        }
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID不合法");
        }
    }

    private void validateQuantity(Integer quantity) {
        if (quantity == null || quantity < MIN_QUANTITY || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("购买数量需在 " + MIN_QUANTITY
                    + "~" + MAX_QUANTITY + " 之间");
        }
    }

    private CartItemVO toVO(CartItem item,
                            Map<Long, Sku> skuMap,
                            Map<Long, Spu> spuMap,
                            Map<Long, String> categoryNames,
                            Map<Long, Stock> stockMap) {
        CartItemVO vo = new CartItemVO();
        vo.setId(item.getId());
        vo.setSkuId(item.getSkuId());
        vo.setQuantity(item.getQuantity());
        vo.setValid(false);

        Sku sku = item.getSkuId() == null ? null : skuMap.get(item.getSkuId());
        if (sku == null || Integer.valueOf(1).equals(sku.getIsDeleted())) {
            vo.setSkuName("商品规格已失效");
            vo.setInvalidReason("商品规格已失效");
            vo.setAvailableStock(0);
            return vo;
        }

        vo.setSpuId(sku.getSpuId());
        vo.setSkuName(sku.getSkuName());
        vo.setSpecName(sku.getSpecName());
        vo.setPrice(sku.getPrice());
        if (sku.getPrice() != null && item.getQuantity() != null) {
            vo.setSubtotal(sku.getPrice()
                    .multiply(BigDecimal.valueOf(item.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP));
        }

        Spu spu = sku.getSpuId() == null ? null : spuMap.get(sku.getSpuId());
        if (spu != null) {
            vo.setSpuName(spu.getSpuName());
            vo.setCoverPlaceholder(spu.getCoverPlaceholder());
            if (spu.getCategoryId() != null) {
                vo.setCategoryName(categoryNames.get(spu.getCategoryId()));
            }
        } else {
            vo.setSpuName("商品已失效");
        }

        Stock stock = stockMap.get(sku.getId());
        vo.setAvailableStock(stock == null || stock.getAvailableQty() == null
                ? 0 : stock.getAvailableQty());

        if (!Integer.valueOf(Sku.STATUS_ON).equals(sku.getStatus())) {
            vo.setInvalidReason("商品规格已下架");
        } else if (spu == null || Integer.valueOf(1).equals(spu.getIsDeleted())) {
            vo.setInvalidReason("商品已失效");
        } else if (!Integer.valueOf(Spu.STATUS_ON).equals(spu.getStatus())) {
            vo.setInvalidReason("商品已下架");
        } else {
            vo.setValid(true);
        }
        return vo;
    }
}
