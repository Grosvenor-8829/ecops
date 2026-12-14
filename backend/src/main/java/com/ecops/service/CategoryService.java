package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.dto.CategoryRequest;
import com.ecops.dto.CategoryVO;
import com.ecops.entity.Category;
import com.ecops.entity.Spu;
import com.ecops.mapper.CategoryMapper;
import com.ecops.mapper.SpuMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商品分类管理服务。
 */
@Service
public class CategoryService {

    private static final Long ROOT_PARENT_ID = 0L;
    private static final int NAME_MAX_LENGTH = 50;

    private final CategoryMapper categoryMapper;
    private final SpuMapper spuMapper;

    public CategoryService(CategoryMapper categoryMapper, SpuMapper spuMapper) {
        this.categoryMapper = categoryMapper;
        this.spuMapper = spuMapper;
    }

    /**
     * 查询全部分类，按 sort 升序、id 升序排列。
     */
    public List<CategoryVO> listCategories() {
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getIsDeleted, 0)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
        return categories.stream().map(this::toVO).toList();
    }

    /**
     * 新增分类。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createCategory(CategoryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String name = requireName(request.getName());
        long parentId = request.getParentId() == null ? ROOT_PARENT_ID : request.getParentId();
        validateParent(parentId, null);
        int sort = request.getSort() == null ? 0 : request.getSort();
        int status = request.getStatus() == null ? Category.STATUS_ENABLED : request.getStatus();
        validateStatus(status);

        Category category = new Category();
        category.setParentId(parentId);
        category.setName(name);
        category.setSort(sort);
        category.setStatus(status);
        category.setIsDeleted(0);
        categoryMapper.insert(category);
        return category.getId();
    }

    /**
     * 编辑分类，未传字段保持原值。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateCategory(Long id, CategoryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Category category = requireCategory(id);
        if (request.getName() != null) {
            category.setName(requireName(request.getName()));
        }
        if (request.getParentId() != null) {
            long parentId = request.getParentId();
            validateParent(parentId, id);
            category.setParentId(parentId);
        }
        if (request.getSort() != null) {
            category.setSort(request.getSort());
        }
        if (request.getStatus() != null) {
            validateStatus(request.getStatus());
            category.setStatus(request.getStatus());
        }
        categoryMapper.updateById(category);
    }

    /**
     * 软删除分类：存在未删除子分类或关联 SPU 时拒绝删除。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        requireCategory(id);
        Long childCount = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                .eq(Category::getParentId, id)
                .eq(Category::getIsDeleted, 0));
        if (childCount != null && childCount > 0) {
            throw new IllegalArgumentException("存在子分类，无法删除");
        }
        Long spuCount = spuMapper.selectCount(new LambdaQueryWrapper<Spu>()
                .eq(Spu::getCategoryId, id)
                .eq(Spu::getIsDeleted, 0));
        if (spuCount != null && spuCount > 0) {
            throw new IllegalArgumentException("分类下存在商品，无法删除");
        }
        Category category = requireCategory(id);
        category.setIsDeleted(1);
        categoryMapper.updateById(category);
    }

    private Category requireCategory(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("分类ID不能为空");
        }
        Category category = categoryMapper.selectById(id);
        if (category == null || Integer.valueOf(1).equals(category.getIsDeleted())) {
            throw new ResourceNotFoundException("分类不存在：" + id);
        }
        return category;
    }

    private void validateParent(Long parentId, Long selfId) {
        if (parentId == null || parentId < 0) {
            throw new IllegalArgumentException("父分类ID不合法");
        }
        if (parentId == 0L) {
            return;
        }
        if (selfId != null && selfId.equals(parentId)) {
            throw new IllegalArgumentException("父分类不能是自身");
        }
        Category parent = categoryMapper.selectById(parentId);
        if (parent == null || Integer.valueOf(1).equals(parent.getIsDeleted())) {
            throw new IllegalArgumentException("父分类不存在：" + parentId);
        }
        if (selfId == null) {
            return;
        }
        Long cursor = parent.getParentId();
        int depth = 0;
        while (cursor != null && cursor != 0L && depth++ < 100) {
            if (selfId.equals(cursor)) {
                throw new IllegalArgumentException("父分类不能是当前分类的子分类");
            }
            Category ancestor = categoryMapper.selectById(cursor);
            if (ancestor == null) {
                break;
            }
            cursor = ancestor.getParentId();
        }
    }

    private String requireName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("分类名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.length() > NAME_MAX_LENGTH) {
            throw new IllegalArgumentException("分类名称长度不能超过" + NAME_MAX_LENGTH);
        }
        return trimmed;
    }

    private void validateStatus(Integer status) {
        if (status == null
                || (status != Category.STATUS_ENABLED && status != Category.STATUS_DISABLED)) {
            throw new IllegalArgumentException("分类状态只能为 0 或 1");
        }
    }

    private CategoryVO toVO(Category category) {
        CategoryVO vo = new CategoryVO();
        vo.setId(category.getId());
        vo.setParentId(category.getParentId());
        vo.setName(category.getName());
        vo.setSort(category.getSort());
        vo.setStatus(category.getStatus());
        vo.setCreatedAt(category.getCreatedAt());
        vo.setUpdatedAt(category.getUpdatedAt());
        return vo;
    }
}
