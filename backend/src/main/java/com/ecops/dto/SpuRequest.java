package com.ecops.dto;

/**
 * SPU 新增/编辑请求体。
 */
public class SpuRequest {

    /** 分类ID */
    private Long categoryId;

    /** 商品名称 */
    private String spuName;

    /** 副标题/卖点 */
    private String subtitle;

    /** 商品描述 */
    private String description;

    /** 状态：0下架 1上架 */
    private Integer status;

    /** 封面静态占位标识（不做文件上传） */
    private String coverPlaceholder;

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getSpuName() {
        return spuName;
    }

    public void setSpuName(String spuName) {
        this.spuName = spuName;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public void setSubtitle(String subtitle) {
        this.subtitle = subtitle;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getCoverPlaceholder() {
        return coverPlaceholder;
    }

    public void setCoverPlaceholder(String coverPlaceholder) {
        this.coverPlaceholder = coverPlaceholder;
    }
}
