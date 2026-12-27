package com.fish.server.service;

import com.fish.common.model.Fish;
import com.fish.common.model.QueryCondition;
import com.fish.server.repository.FishRepository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 鱼类数据服务。
 * 负责保存服务器当前的鱼类工作数据，并根据查询条件过滤和排序。
 * 查询过程不修改原始工作数据。
 */
public class FishService {

    private static final String SORT_FIELD_MAX_LENGTH = "maxLengthCm";

    private final FishRepository repository;

    /** 服务器当前工作数据，加载成功后整体替换，查询时只读 */
    private volatile List<Fish> workingData = List.of();

    public FishService(FishRepository repository) {
        this.repository = repository;
    }

    /**
     * 启动时从数据源加载鱼类资料。
     * 数据全部读取成功后，才替换服务器当前工作数据。
     */
    public void init() throws IOException {
        repository.load();
        workingData = List.copyOf(repository.findAll());
    }

    /**
     * 返回全部鱼类资料（副本，调用方修改不影响服务器工作数据）。
     */
    public List<Fish> findAll() {
        return new ArrayList<>(workingData);
    }

    /**
     * 根据查询条件过滤并排序，返回新的结果列表，不修改原始工作数据。
     * 查询步骤：keyword 过滤 -> family 过滤 -> habitat 过滤 -> 按 sortField/sortOrder 排序。
     *
     * @param condition 查询条件，各字段为空字符串表示不限制
     * @return 查询结果列表，没有匹配时返回空列表
     * @throws IllegalArgumentException 排序字段或排序顺序非法
     */
    public List<Fish> query(QueryCondition condition) {
        String keyword = normalize(condition.getKeyword());
        String family = normalize(condition.getFamily());
        String habitat = normalize(condition.getHabitat());
        String sortField = normalize(condition.getSortField());
        String sortOrder = normalize(condition.getSortOrder());

        // 校验排序参数
        boolean sortRequested = !sortField.isEmpty();
        if (sortRequested && !SORT_FIELD_MAX_LENGTH.equalsIgnoreCase(sortField)) {
            throw new IllegalArgumentException("不支持的排序字段：" + condition.getSortField());
        }
        if (!sortOrder.isEmpty() && !"ASC".equalsIgnoreCase(sortOrder) && !"DESC".equalsIgnoreCase(sortOrder)) {
            throw new IllegalArgumentException("排序顺序必须为 ASC 或 DESC：" + condition.getSortOrder());
        }

        // 过滤：多个条件同时填写时使用 AND
        List<Fish> result = workingData.stream()
                .filter(fish -> matchesKeyword(fish, keyword))
                .filter(fish -> matchesFamily(fish, family))
                .filter(fish -> matchesHabitat(fish, habitat))
                .collect(Collectors.toList());

        // 排序：不改变原始列表顺序，只排序结果列表
        if (sortRequested) {
            boolean asc = !"DESC".equalsIgnoreCase(sortOrder);
            result.sort(lengthComparator(asc));
        }
        return result;
    }

    /**
     * keyword 匹配中文名、学名或描述，不区分大小写，按包含关系处理。
     */
    private boolean matchesKeyword(Fish fish, String keyword) {
        if (keyword.isEmpty()) {
            return true;
        }
        String lowerKeyword = keyword.toLowerCase(Locale.ROOT);
        return containsIgnoreCase(fish.getNameCn(), lowerKeyword)
                || containsIgnoreCase(fish.getScientificName(), lowerKeyword)
                || containsIgnoreCase(fish.getDescription(), lowerKeyword);
    }

    private boolean containsIgnoreCase(String text, String lowerKeyword) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }

    /**
     * family 精确匹配，空条件不限制。
     */
    private boolean matchesFamily(Fish fish, String family) {
        return family.isEmpty() || (fish.getFamily() != null && fish.getFamily().equals(family));
    }

    /**
     * habitat 精确匹配，空条件不限制。
     */
    private boolean matchesHabitat(Fish fish, String habitat) {
        return habitat.isEmpty() || (fish.getHabitat() != null && fish.getHabitat().equals(habitat));
    }

    /**
     * maxLengthCm 数值排序，ASC 从小到大、DESC 从大到小，空值始终放在最后。
     */
    private Comparator<Fish> lengthComparator(boolean asc) {
        Comparator<Double> valueComparator = asc
                ? Comparator.naturalOrder()
                : Comparator.reverseOrder();
        return Comparator.comparing(Fish::getMaxLengthCm, Comparator.nullsLast(valueComparator));
    }

    /**
     * 查询参数去 null 并去除首尾空白，保证空条件统一为空字符串。
     */
    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
