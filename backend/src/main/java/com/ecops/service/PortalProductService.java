package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.PortalProductDetailVO;
import com.ecops.dto.PortalProductVO;
import com.ecops.dto.PortalSkuVO;
import com.ecops.dto.SkuSpecAttrVO;
import com.ecops.entity.Category;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.mapper.CategoryMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 前台商品查询服务：只返回上架 SPU 与上架 SKU。
 */
@Service
public class PortalProductService {

    private static final long MAX_PAGE_SIZE = 100L;

    private final SpuMapper spuMapper;
    private final SkuMapper skuMapper;
    private final CategoryMapper categoryMapper;
    private final ObjectMapper objectMapper;

    public PortalProductService(SpuMapper spuMapper,
                                SkuMapper skuMapper,
                                CategoryMapper categoryMapper,
                                ObjectMapper objectMapper) {
        this.spuMapper = spuMapper;
        this.skuMapper = skuMapper;
        this.categoryMapper = categoryMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 前台商品分页查询：仅上架 SPU，支持分类与关键词（商品名/副标题）。
     */
    public PageResult<PortalProductVO> pageProducts(long pageNum,
                                                    long pageSize,
                                                    Long categoryId,
                                                    String keyword) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);

        LambdaQueryWrapper<Spu> wrapper = new LambdaQueryWrapper<Spu>()
                .eq(Spu::getIsDeleted, 0)
                .eq(Spu::getStatus, Spu.STATUS_ON)
                .eq(categoryId != null, Spu::getCategoryId, categoryId);
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(Spu::getSpuName, kw).or().like(Spu::getSubtitle, kw));
        }
        wrapper.orderByAsc(Spu::getId);

        Page<Spu> page = spuMapper.selectPage(new Page<>(safePageNum, safePageSize), wrapper);
        List<Spu> records = page.getRecords();
        Map<Long, String> categoryNames = loadCategoryNames(records);
        Map<Long, BigDecimal> minPrices = loadMinPrices(records);

        List<PortalProductVO> result = records.stream()
                .map(spu -> toProductVO(spu, categoryNames.get(spu.getCategoryId()),
                        minPrices.get(spu.getId())))
                .toList();
        return new PageResult<>(result, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 前台商品详情：上架 SPU + 其上架 SKU。
     */
    public PortalProductDetailVO getProductDetail(Long spuId) {
        if (spuId == null) {
            throw new IllegalArgumentException("spuId 不能为空");
        }
        Spu spu = spuMapper.selectById(spuId);
        if (spu == null
                || Integer.valueOf(1).equals(spu.getIsDeleted())
                || !Integer.valueOf(Spu.STATUS_ON).equals(spu.getStatus())) {
            throw new ResourceNotFoundException("商品不存在或已下架：" + spuId);
        }
        Category category = spu.getCategoryId() == null
                ? null : categoryMapper.selectById(spu.getCategoryId());
        List<Sku> skus = skuMapper.selectList(new LambdaQueryWrapper<Sku>()
                .eq(Sku::getSpuId, spuId)
                .eq(Sku::getIsDeleted, 0)
                .eq(Sku::getStatus, Sku.STATUS_ON)
                .orderByAsc(Sku::getId));
        List<PortalSkuVO> skuVOs = skus == null ? List.of() : skus.stream().map(this::toSkuVO).toList();
        BigDecimal minPrice = skuVOs.stream()
                .map(PortalSkuVO::getPrice)
                .filter(price -> price != null)
                .min(BigDecimal::compareTo)
                .orElse(null);

        PortalProductDetailVO vo = new PortalProductDetailVO();
        fillProductVO(vo, spu, category == null ? null : category.getName(), minPrice);
        vo.setSkus(skuVOs);
        return vo;
    }

    private Map<Long, String> loadCategoryNames(List<Spu> spus) {
        Set<Long> categoryIds = spus.stream()
                .map(Spu::getCategoryId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (Category category : categoryMapper.selectBatchIds(categoryIds)) {
            names.put(category.getId(), category.getName());
        }
        return names;
    }

    private Map<Long, BigDecimal> loadMinPrices(List<Spu> spus) {
        Set<Long> spuIds = spus.stream().map(Spu::getId).collect(Collectors.toSet());
        if (spuIds.isEmpty()) {
            return Map.of();
        }
        List<Sku> skus = skuMapper.selectList(new LambdaQueryWrapper<Sku>()
                .in(Sku::getSpuId, spuIds)
                .eq(Sku::getIsDeleted, 0)
                .eq(Sku::getStatus, Sku.STATUS_ON));
        Map<Long, BigDecimal> minPrices = new HashMap<>();
        if (skus == null) {
            return minPrices;
        }
        for (Sku sku : skus) {
            if (sku.getSpuId() == null || sku.getPrice() == null) {
                continue;
            }
            minPrices.merge(sku.getSpuId(), sku.getPrice(),
                    (current, candidate) -> current.compareTo(candidate) <= 0 ? current : candidate);
        }
        return minPrices;
    }

    private PortalProductVO toProductVO(Spu spu, String categoryName, BigDecimal minPrice) {
        PortalProductVO vo = new PortalProductVO();
        fillProductVO(vo, spu, categoryName, minPrice);
        return vo;
    }

    private void fillProductVO(PortalProductVO vo,
                               Spu spu,
                               String categoryName,
                               BigDecimal minPrice) {
        vo.setId(spu.getId());
        vo.setCategoryId(spu.getCategoryId());
        vo.setCategoryName(categoryName);
        vo.setSpuName(spu.getSpuName());
        vo.setSubtitle(spu.getSubtitle());
        vo.setDescription(spu.getDescription());
        vo.setCoverPlaceholder(spu.getCoverPlaceholder());
        vo.setMinPrice(minPrice);
    }

    private PortalSkuVO toSkuVO(Sku sku) {
        PortalSkuVO vo = new PortalSkuVO();
        vo.setId(sku.getId());
        vo.setSpuId(sku.getSpuId());
        vo.setSkuCode(sku.getSkuCode());
        vo.setSkuName(sku.getSkuName());
        vo.setSpecName(sku.getSpecName());
        vo.setSpecAttrs(parseSpecAttrs(sku.getSpecAttrs()));
        vo.setPrice(sku.getPrice());
        return vo;
    }

    private List<SkuSpecAttrVO> parseSpecAttrs(String json) {
        if (json == null || json.trim().isEmpty()) {
            return List.of();
        }
        try {
            List<SkuSpecAttrVO> attrs = objectMapper.readValue(
                    json, new TypeReference<List<SkuSpecAttrVO>>() { });
            return attrs == null ? List.of() : attrs;
        } catch (Exception e) {
            return List.of();
        }
    }
}
