package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.dto.PortalCategoryVO;
import com.ecops.entity.Category;
import com.ecops.entity.Spu;
import com.ecops.mapper.CategoryMapper;
import com.ecops.mapper.SpuMapper;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 前台分类查询服务：只返回启用分类，且仅保留存在已上架商品的分类。
 */
@Service
public class PortalCategoryService {

    private final CategoryMapper categoryMapper;
    private final SpuMapper spuMapper;

    public PortalCategoryService(CategoryMapper categoryMapper, SpuMapper spuMapper) {
        this.categoryMapper = categoryMapper;
        this.spuMapper = spuMapper;
    }

    /**
     * 前台分类列表，按 sort、id 升序；附带已上架 SPU 数。
     */
    public List<PortalCategoryVO> listCategories() {
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getIsDeleted, 0)
                .eq(Category::getStatus, Category.STATUS_ENABLED)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
        if (categories == null || categories.isEmpty()) {
            return List.of();
        }

        List<Spu> onShelfSpus = spuMapper.selectList(new LambdaQueryWrapper<Spu>()
                .select(Spu::getCategoryId)
                .eq(Spu::getIsDeleted, 0)
                .eq(Spu::getStatus, Spu.STATUS_ON));
        Map<Long, Long> countMap = new HashMap<>();
        if (onShelfSpus != null) {
            for (Spu spu : onShelfSpus) {
                if (spu.getCategoryId() != null) {
                    countMap.merge(spu.getCategoryId(), 1L, Long::sum);
                }
            }
        }

        return categories.stream()
                .filter(category -> countMap.getOrDefault(category.getId(), 0L) > 0)
                .map(category -> {
                    PortalCategoryVO vo = new PortalCategoryVO();
                    vo.setId(category.getId());
                    vo.setName(category.getName());
                    vo.setProductCount(countMap.getOrDefault(category.getId(), 0L));
                    return vo;
                })
                .toList();
    }
}
