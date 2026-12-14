package com.ecops.dto;

/**
 * 分类新增/编辑请求体。
 */
public class CategoryRequest {

    /** 父分类ID，0 表示顶级，新增时为空默认 0 */
    private Long parentId;

    /** 分类名称 */
    private String name;

    /** 排序值，越小越靠前 */
    private Integer sort;

    /** 状态：1启用 0禁用 */
    private Integer status;

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getSort() {
        return sort;
    }

    public void setSort(Integer sort) {
        this.sort = sort;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }
}
