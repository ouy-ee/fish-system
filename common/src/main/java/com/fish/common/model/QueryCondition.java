package com.fish.common.model;

/**
 * 鱼类查询条件，供前后端共用，保证双方使用同一套查询字段。
 * 所有字段为空字符串时表示不限制该条件。
 */
public class QueryCondition {
    /** 关键词：匹配中文名、学名或描述 */
    private String keyword;
    /** 所属科：精确匹配 */
    private String family;
    /** 生境：精确匹配 */
    private String habitat;
    /** 排序字段，当前阶段支持 maxLengthCm */
    private String sortField;
    /** 排序顺序：ASC 升序，DESC 降序 */
    private String sortOrder;

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getFamily() {
        return family;
    }

    public void setFamily(String family) {
        this.family = family;
    }

    public String getHabitat() {
        return habitat;
    }

    public void setHabitat(String habitat) {
        this.habitat = habitat;
    }

    public String getSortField() {
        return sortField;
    }

    public void setSortField(String sortField) {
        this.sortField = sortField;
    }

    public String getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(String sortOrder) {
        this.sortOrder = sortOrder;
    }
}
