package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.SkuRequest;
import com.ecops.dto.SkuSpecAttrVO;
import com.ecops.dto.SkuVO;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.entity.Stock;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import com.ecops.mapper.StockMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商品 SKU 管理服务。
 */
@Service
public class SkuService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int SKU_CODE_MAX_LENGTH = 64;
    private static final int SKU_NAME_MAX_LENGTH = 100;
    private static final int SPEC_NAME_MAX_LENGTH = 100;
    private static final int SPEC_ATTRS_MAX_COUNT = 10;
    private static final int SPEC_ATTR_NAME_MAX_LENGTH = 30;
    private static final int SPEC_ATTR_VALUE_MAX_LENGTH = 100;
    private static final int SPEC_ATTRS_JSON_MAX_LENGTH = 4000;

    private final SkuMapper skuMapper;
    private final SpuMapper spuMapper;
    private final StockMapper stockMapper;
    private final ObjectMapper objectMapper;

    public SkuService(SkuMapper skuMapper,
                      SpuMapper spuMapper,
                      StockMapper stockMapper,
                      ObjectMapper objectMapper) {
        this.skuMapper = skuMapper;
        this.spuMapper = spuMapper;
        this.stockMapper = stockMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 分页查询 SKU，可按 SPU 过滤；未传 spuId 时查询全部 SKU。
     */
    public PageResult<SkuVO> pageSkus(long pageNum, long pageSize, Long spuId) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);

        LambdaQueryWrapper<Sku> wrapper = new LambdaQueryWrapper<Sku>()
                .eq(Sku::getIsDeleted, 0)
                .eq(spuId != null, Sku::getSpuId, spuId)
                .orderByAsc(Sku::getId);

        Page<Sku> page = skuMapper.selectPage(new Page<>(safePageNum, safePageSize), wrapper);
        Map<Long, String> spuNames = loadSpuNames(page.getRecords());
        List<SkuVO> records = page.getRecords().stream()
                .map(sku -> toVO(sku, spuNames.get(sku.getSpuId())))
                .toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 新增 SKU，默认下架状态，并初始化库存记录（可用 0、预占 0）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createSku(SkuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Long spuId = request.getSpuId();
        if (spuId == null) {
            throw new IllegalArgumentException("spuId 不能为空");
        }
        validateSpu(spuId);
        String skuCode = requireSkuCode(request.getSkuCode());
        ensureSkuCodeUnique(skuCode, null);
        String skuName = requireSkuName(request.getSkuName());
        String specName = checkLength(request.getSpecName(), SPEC_NAME_MAX_LENGTH, "规格名称");
        BigDecimal price = requirePrice(request.getPrice());
        int status = request.getStatus() == null ? Sku.STATUS_OFF : request.getStatus();
        validateStatus(status);

        Sku sku = new Sku();
        sku.setSpuId(spuId);
        sku.setSkuCode(skuCode);
        sku.setSkuName(skuName);
        sku.setSpecName(specName);
        sku.setSpecAttrs(serializeSpecAttrs(request.getSpecAttrs()));
        sku.setPrice(price);
        sku.setStatus(status);
        sku.setIsDeleted(0);
        skuMapper.insert(sku);

        Stock stock = new Stock();
        stock.setSkuId(sku.getId());
        stock.setAvailableQty(0);
        stock.setLockedQty(0);
        stock.setVersion(0);
        stock.setIsDeleted(0);
        stockMapper.insert(stock);
        return sku.getId();
    }

    /**
     * 编辑 SKU，未传字段保持原值。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateSku(Long id, SkuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Sku sku = requireSku(id);
        if (request.getSpuId() != null) {
            validateSpu(request.getSpuId());
            sku.setSpuId(request.getSpuId());
        }
        if (request.getSkuCode() != null) {
            String skuCode = requireSkuCode(request.getSkuCode());
            ensureSkuCodeUnique(skuCode, id);
            sku.setSkuCode(skuCode);
        }
        if (request.getSkuName() != null) {
            sku.setSkuName(requireSkuName(request.getSkuName()));
        }
        if (request.getSpecName() != null) {
            sku.setSpecName(checkLength(request.getSpecName(), SPEC_NAME_MAX_LENGTH, "规格名称"));
        }
        if (request.getSpecAttrs() != null) {
            sku.setSpecAttrs(serializeSpecAttrs(request.getSpecAttrs()));
        }
        if (request.getPrice() != null) {
            sku.setPrice(requirePrice(request.getPrice()));
        }
        if (request.getStatus() != null) {
            validateStatus(request.getStatus());
            sku.setStatus(request.getStatus());
        }
        skuMapper.updateById(sku);
    }

    /**
     * 上下架切换。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        validateStatus(status);
        Sku sku = requireSku(id);
        sku.setStatus(status);
        skuMapper.updateById(sku);
    }

    /**
     * 软删除 SKU（保留库存记录与历史流水）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteSku(Long id) {
        Sku sku = requireSku(id);
        sku.setIsDeleted(1);
        skuMapper.updateById(sku);
    }

    private Sku requireSku(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("SKU ID不能为空");
        }
        Sku sku = skuMapper.selectById(id);
        if (sku == null || Integer.valueOf(1).equals(sku.getIsDeleted())) {
            throw new ResourceNotFoundException("SKU不存在：" + id);
        }
        return sku;
    }

    private void validateSpu(Long spuId) {
        Spu spu = spuMapper.selectById(spuId);
        if (spu == null || Integer.valueOf(1).equals(spu.getIsDeleted())) {
            throw new IllegalArgumentException("SPU不存在：" + spuId);
        }
    }

    private String requireSkuCode(String skuCode) {
        if (skuCode == null || skuCode.trim().isEmpty()) {
            throw new IllegalArgumentException("SKU编码不能为空");
        }
        String trimmed = skuCode.trim();
        if (trimmed.length() > SKU_CODE_MAX_LENGTH) {
            throw new IllegalArgumentException("SKU编码长度不能超过" + SKU_CODE_MAX_LENGTH);
        }
        return trimmed;
    }

    private void ensureSkuCodeUnique(String skuCode, Long excludeId) {
        // uk_sku_code 唯一约束覆盖软删除记录，因此查重不限定 is_deleted
        Long count = skuMapper.selectCount(new LambdaQueryWrapper<Sku>()
                .eq(Sku::getSkuCode, skuCode)
                .ne(excludeId != null, Sku::getId, excludeId));
        if (count != null && count > 0) {
            throw new IllegalArgumentException("SKU编码已存在：" + skuCode);
        }
    }

    private String requireSkuName(String skuName) {
        if (skuName == null || skuName.trim().isEmpty()) {
            throw new IllegalArgumentException("SKU名称不能为空");
        }
        String trimmed = skuName.trim();
        if (trimmed.length() > SKU_NAME_MAX_LENGTH) {
            throw new IllegalArgumentException("SKU名称长度不能超过" + SKU_NAME_MAX_LENGTH);
        }
        return trimmed;
    }

    private String checkLength(String value, int maxLength, String label) {
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(label + "长度不能超过" + maxLength);
        }
        return value;
    }

    private BigDecimal requirePrice(BigDecimal price) {
        if (price == null) {
            throw new IllegalArgumentException("价格不能为空");
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("价格不能小于 0");
        }
        return price;
    }

    private void validateStatus(Integer status) {
        if (status == null || (status != Sku.STATUS_ON && status != Sku.STATUS_OFF)) {
            throw new IllegalArgumentException("SKU状态只能为 0 或 1");
        }
    }

    private String serializeSpecAttrs(List<SkuSpecAttrVO> attrs) {
        List<SkuSpecAttrVO> normalized = new ArrayList<>();
        if (attrs != null) {
            if (attrs.size() > SPEC_ATTRS_MAX_COUNT) {
                throw new IllegalArgumentException("规格属性数量不能超过" + SPEC_ATTRS_MAX_COUNT);
            }
            Set<String> names = new HashSet<>();
            for (SkuSpecAttrVO attr : attrs) {
                if (attr == null) {
                    continue;
                }
                String name = attr.getName() == null ? "" : attr.getName().trim();
                String value = attr.getValue() == null ? "" : attr.getValue().trim();
                if (name.isEmpty()) {
                    throw new IllegalArgumentException("规格属性名称不能为空");
                }
                if (value.isEmpty()) {
                    throw new IllegalArgumentException("规格属性值不能为空");
                }
                if (name.length() > SPEC_ATTR_NAME_MAX_LENGTH) {
                    throw new IllegalArgumentException("规格属性名称长度不能超过" + SPEC_ATTR_NAME_MAX_LENGTH);
                }
                if (value.length() > SPEC_ATTR_VALUE_MAX_LENGTH) {
                    throw new IllegalArgumentException("规格属性值长度不能超过" + SPEC_ATTR_VALUE_MAX_LENGTH);
                }
                if (!names.add(name)) {
                    throw new IllegalArgumentException("规格属性名称不能重复：" + name);
                }
                SkuSpecAttrVO item = new SkuSpecAttrVO();
                item.setName(name);
                item.setValue(value);
                normalized.add(item);
            }
        }
        try {
            String json = objectMapper.writeValueAsString(normalized);
            if (json.length() > SPEC_ATTRS_JSON_MAX_LENGTH) {
                throw new IllegalArgumentException("规格属性内容过长");
            }
            return json;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("规格属性数据格式不正确");
        }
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

    private Map<Long, String> loadSpuNames(List<Sku> skus) {
        Set<Long> spuIds = skus.stream()
                .map(Sku::getSpuId)
                .collect(Collectors.toSet());
        if (spuIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (Spu spu : spuMapper.selectBatchIds(spuIds)) {
            names.put(spu.getId(), spu.getSpuName());
        }
        return names;
    }

    private SkuVO toVO(Sku sku, String spuName) {
        SkuVO vo = new SkuVO();
        vo.setId(sku.getId());
        vo.setSpuId(sku.getSpuId());
        vo.setSpuName(spuName);
        vo.setSkuCode(sku.getSkuCode());
        vo.setSkuName(sku.getSkuName());
        vo.setSpecName(sku.getSpecName());
        vo.setSpecAttrs(parseSpecAttrs(sku.getSpecAttrs()));
        vo.setPrice(sku.getPrice());
        vo.setStatus(sku.getStatus());
        vo.setCreatedAt(sku.getCreatedAt());
        vo.setUpdatedAt(sku.getUpdatedAt());
        return vo;
    }
}
