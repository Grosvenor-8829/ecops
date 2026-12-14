package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.SpuRequest;
import com.ecops.dto.SpuVO;
import com.ecops.entity.Category;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.mapper.CategoryMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商品 SPU 管理服务。
 */
@Service
public class SpuService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int SPU_NAME_MAX_LENGTH = 100;
    private static final int SUBTITLE_MAX_LENGTH = 200;
    private static final int COVER_MAX_LENGTH = 100;

    private final SpuMapper spuMapper;
    private final SkuMapper skuMapper;
    private final CategoryMapper categoryMapper;

    public SpuService(SpuMapper spuMapper, SkuMapper skuMapper, CategoryMapper categoryMapper) {
        this.spuMapper = spuMapper;
        this.skuMapper = skuMapper;
        this.categoryMapper = categoryMapper;
    }

    /**
     * 分页查询 SPU，支持关键词（商品名/副标题）、分类、上下架状态筛选。
     */
    public PageResult<SpuVO> pageSpus(long pageNum, long pageSize, String keyword,
                                      Long categoryId, Integer status) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);

        LambdaQueryWrapper<Spu> wrapper = new LambdaQueryWrapper<Spu>()
                .eq(Spu::getIsDeleted, 0)
                .eq(categoryId != null, Spu::getCategoryId, categoryId)
                .eq(status != null, Spu::getStatus, status);
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(Spu::getSpuName, kw).or().like(Spu::getSubtitle, kw));
        }
        wrapper.orderByDesc(Spu::getId);

        Page<Spu> page = spuMapper.selectPage(new Page<>(safePageNum, safePageSize), wrapper);
        Map<Long, String> categoryNames = loadCategoryNames(page.getRecords());
        List<SpuVO> records = page.getRecords().stream()
                .map(spu -> toVO(spu, categoryNames.get(spu.getCategoryId())))
                .toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 新增 SPU，默认下架状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createSpu(SpuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Long categoryId = request.getCategoryId();
        if (categoryId == null) {
            throw new IllegalArgumentException("categoryId 不能为空");
        }
        validateCategory(categoryId);
        String spuName = requireSpuName(request.getSpuName());
        String subtitle = checkLength(request.getSubtitle(), SUBTITLE_MAX_LENGTH, "副标题");
        String cover = checkLength(request.getCoverPlaceholder(), COVER_MAX_LENGTH, "封面占位标识");
        int status = request.getStatus() == null ? Spu.STATUS_OFF : request.getStatus();
        validateStatus(status);

        Spu spu = new Spu();
        spu.setCategoryId(categoryId);
        spu.setSpuName(spuName);
        spu.setSubtitle(subtitle);
        spu.setDescription(request.getDescription());
        spu.setStatus(status);
        spu.setCoverPlaceholder(cover);
        spu.setIsDeleted(0);
        spuMapper.insert(spu);
        return spu.getId();
    }

    /**
     * 编辑 SPU，未传字段保持原值。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateSpu(Long id, SpuRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Spu spu = requireSpu(id);
        if (request.getCategoryId() != null) {
            validateCategory(request.getCategoryId());
            spu.setCategoryId(request.getCategoryId());
        }
        if (request.getSpuName() != null) {
            spu.setSpuName(requireSpuName(request.getSpuName()));
        }
        if (request.getSubtitle() != null) {
            spu.setSubtitle(checkLength(request.getSubtitle(), SUBTITLE_MAX_LENGTH, "副标题"));
        }
        if (request.getDescription() != null) {
            spu.setDescription(request.getDescription());
        }
        if (request.getStatus() != null) {
            validateStatus(request.getStatus());
            spu.setStatus(request.getStatus());
        }
        if (request.getCoverPlaceholder() != null) {
            spu.setCoverPlaceholder(
                    checkLength(request.getCoverPlaceholder(), COVER_MAX_LENGTH, "封面占位标识"));
        }
        spuMapper.updateById(spu);
    }

    /**
     * 上下架切换。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        validateStatus(status);
        Spu spu = requireSpu(id);
        spu.setStatus(status);
        spuMapper.updateById(spu);
    }

    /**
     * 软删除 SPU，同时软删除其下 SKU。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteSpu(Long id) {
        Spu spu = requireSpu(id);
        spu.setIsDeleted(1);
        spuMapper.updateById(spu);
        skuMapper.update(null, new LambdaUpdateWrapper<Sku>()
                .set(Sku::getIsDeleted, 1)
                .eq(Sku::getSpuId, id)
                .eq(Sku::getIsDeleted, 0));
    }

    private Spu requireSpu(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("SPU ID不能为空");
        }
        Spu spu = spuMapper.selectById(id);
        if (spu == null || Integer.valueOf(1).equals(spu.getIsDeleted())) {
            throw new ResourceNotFoundException("SPU不存在：" + id);
        }
        return spu;
    }

    private void validateCategory(Long categoryId) {
        Category category = categoryMapper.selectById(categoryId);
        if (category == null || Integer.valueOf(1).equals(category.getIsDeleted())) {
            throw new IllegalArgumentException("分类不存在：" + categoryId);
        }
    }

    private String requireSpuName(String spuName) {
        if (spuName == null || spuName.trim().isEmpty()) {
            throw new IllegalArgumentException("商品名称不能为空");
        }
        String trimmed = spuName.trim();
        if (trimmed.length() > SPU_NAME_MAX_LENGTH) {
            throw new IllegalArgumentException("商品名称长度不能超过" + SPU_NAME_MAX_LENGTH);
        }
        return trimmed;
    }

    private String checkLength(String value, int maxLength, String label) {
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(label + "长度不能超过" + maxLength);
        }
        return value;
    }

    private void validateStatus(Integer status) {
        if (status == null || (status != Spu.STATUS_ON && status != Spu.STATUS_OFF)) {
            throw new IllegalArgumentException("SPU状态只能为 0 或 1");
        }
    }

    private Map<Long, String> loadCategoryNames(List<Spu> spus) {
        Set<Long> categoryIds = spus.stream()
                .map(Spu::getCategoryId)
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

    private SpuVO toVO(Spu spu, String categoryName) {
        SpuVO vo = new SpuVO();
        vo.setId(spu.getId());
        vo.setCategoryId(spu.getCategoryId());
        vo.setCategoryName(categoryName);
        vo.setSpuName(spu.getSpuName());
        vo.setSubtitle(spu.getSubtitle());
        vo.setDescription(spu.getDescription());
        vo.setStatus(spu.getStatus());
        vo.setCoverPlaceholder(spu.getCoverPlaceholder());
        vo.setCreatedAt(spu.getCreatedAt());
        vo.setUpdatedAt(spu.getUpdatedAt());
        return vo;
    }
}
