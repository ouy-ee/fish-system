package com.fish.server.service;

import com.fish.common.model.Fish;

/**
 * 鱼类资料校验类。
 * 只负责校验字段，不负责读取 Socket 或修改界面。
 * 服务器必须再次校验，不能只依赖客户端校验。
 */
public class FishValidator {

    private FishValidator() {
    }

    /**
     * 清洗字段：去除所有字符串字段首尾空格。
     */
    public static void trim(Fish fish) {
        if (fish == null) {
            return;
        }
        fish.setId(trimToNull(fish.getId()));
        fish.setNameCn(trimToNull(fish.getNameCn()));
        fish.setScientificName(trimToNull(fish.getScientificName()));
        fish.setFamily(trimToNull(fish.getFamily()));
        fish.setHabitat(trimToNull(fish.getHabitat()));
        fish.setSourceRef(trimToNull(fish.getSourceRef()));
        fish.setDescription(trimToNull(fish.getDescription()));
    }

    /**
     * 校验字段规则。返回错误信息，返回 null 表示校验通过。
     *
     * 规则：
     * - id 不能为空
     * - nameCn 不能为空
     * - maxLengthCm 可以为空，不为空时不能是负数
     * - 其他字段允许为空
     */
    public static String validate(Fish fish) {
        if (fish == null) {
            return "鱼类资料不能为空";
        }
        if (isBlank(fish.getId())) {
            return "鱼类编号不能为空";
        }
        if (isBlank(fish.getNameCn())) {
            return "中文名不能为空";
        }
        if (fish.getMaxLengthCm() != null && fish.getMaxLengthCm() < 0) {
            return "体长不能为负数";
        }
        return null;
    }

    private static String trimToNull(String value) {
        return value == null ? null : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
