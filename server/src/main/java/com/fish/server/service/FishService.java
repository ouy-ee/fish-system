package com.fish.server.service;

import com.fish.common.constant.SystemConstants;
import com.fish.common.model.Fish;
import com.fish.common.model.QueryCondition;
import com.fish.common.protocol.Response;
import com.fish.server.config.ServerConfig;
import com.fish.server.repository.FishRepository;
import com.fish.server.util.OperationLogService;
import com.fish.server.util.ServerLogger;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 鱼类数据服务。
 * 负责查询以及新增、修改、删除服务器当前工作数据。
 * 查询过程不修改原始工作数据；修改操作统一由本类管理，
 * 检查 id 和写入数据在同一个 synchronized 临界区内完成，保证线程安全。
 * 修改操作与 FileService 的文件操作共享 repository 锁，
 * 保证保存/打开/恢复与增删改之间不会交叉执行，未保存状态不会错乱。
 */
public class FishService {

    /** 排序字段：鱼类编号 */
    private static final String SORT_FIELD_ID = "id";
    /** 排序字段：最大体长 */
    private static final String SORT_FIELD_MAX_LENGTH = "maxLengthCm";

    private final FishRepository repository;
    private final FileService fileService;

    public FishService(FishRepository repository, FileService fileService) {
        this.repository = repository;
        this.fileService = fileService;
    }

    /**
     * 启动时从数据源加载鱼类资料。
     * 数据全部读取成功后，才替换服务器当前工作数据。
     */
    public void init() throws IOException {
        repository.load();
    }

    /**
     * 返回全部鱼类资料（副本，调用方修改不影响服务器工作数据）。
     */
    public List<Fish> findAll() {
        return repository.findAll();
    }

    /**
     * 按 id 查找一条鱼类资料，用于详情查看和对比。
     *
     * @return 鱼类资料，不存在时返回 null
     */
    public Fish findById(String id) {
        if (id == null || id.trim().isEmpty()) {
            return null;
        }
        synchronized (repository) {
            for (Fish fish : repository.findAll()) {
                if (id.trim().equals(fish.getId())) {
                    return fish;
                }
            }
            return null;
        }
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

        // 校验排序参数：排序字段只允许 id 或 maxLengthCm（忽略大小写），空字符串表示不排序
        boolean sortRequested = !sortField.isEmpty();
        if (sortRequested && !SORT_FIELD_ID.equalsIgnoreCase(sortField)
                && !SORT_FIELD_MAX_LENGTH.equalsIgnoreCase(sortField)) {
            throw new IllegalArgumentException("不支持的排序字段：" + condition.getSortField());
        }
        if (!sortOrder.isEmpty() && !"ASC".equalsIgnoreCase(sortOrder) && !"DESC".equalsIgnoreCase(sortOrder)) {
            throw new IllegalArgumentException("排序顺序必须为 ASC 或 DESC：" + condition.getSortOrder());
        }

        // 过滤：多个条件同时填写时使用 AND，基于当前工作数据副本查询
        List<Fish> result = repository.findAll().stream()
                .filter(fish -> matchesKeyword(fish, keyword))
                .filter(fish -> matchesFamily(fish, family))
                .filter(fish -> matchesHabitat(fish, habitat))
                .collect(Collectors.toList());

        // 排序：不改变原始列表顺序，只排序结果列表
        if (sortRequested) {
            boolean asc = !"DESC".equalsIgnoreCase(sortOrder);
            if (SORT_FIELD_ID.equalsIgnoreCase(sortField)) {
                result.sort(idComparator(asc));
            } else {
                result.sort(lengthComparator(asc));
            }
        }
        return result;
    }

    /**
     * 新增一条鱼类资料。
     * 校验字段 -> 检查 id 重复 -> 加入当前工作数据 -> 标记未保存。
     * 检查 id 与写入在同一临界区内完成，失败时不改变原数据。
     *
     * @param fish     新增的鱼类资料，字段会被去除首尾空格
     * @param operator 操作人（clientId），用于日志记录
     */
    public Response<?> addFish(Fish fish, String operator) {
        synchronized (repository) {
            FishValidator.trim(fish);
            String error = FishValidator.validate(fish);
            if (error != null) {
                ServerLogger.warn("新增鱼类校验失败 operator=" + operator + " 原因：" + error);
                OperationLogService.log(operator, "ADD", fish == null ? null : fish.getId(), "FAILED");
                return new Response<>(ServerConfig.BAD_REQUEST, error, null);
            }
            if (repository.existsById(fish.getId())) {
                ServerLogger.warn("新增鱼类编号重复 operator=" + operator + " id=" + fish.getId());
                OperationLogService.log(operator, "ADD", fish.getId(), "FAILED");
                return new Response<>(ServerConfig.CONFLICT, "鱼类编号已存在", null);
            }
            repository.add(fish);
            fileService.markDirty();
            DataVersionService.getInstance().recordChange(operator);
            ServerLogger.info("新增鱼类成功 operator=" + operator + " id=" + fish.getId());
            OperationLogService.log(operator, "ADD", fish.getId(), "SUCCESS");
            return new Response<>(SystemConstants.SUCCESS, "新增成功", new IdData(fish.getId()));
        }
    }

    /**
     * 修改一条鱼类资料。
     * 校验字段 -> 检查 id 存在 -> 按 id 替换资料 -> 标记未保存。
     * id 只用于定位、不会被修改。
     * 检查 id 与写入在同一临界区内完成，修改失败时原资料保持不变。
     *
     * @param fish     修改后的鱼类资料
     * @param operator 操作人（clientId），用于日志记录
     */
    public Response<?> updateFish(Fish fish, String operator) {
        synchronized (repository) {
            FishValidator.trim(fish);
            String error = FishValidator.validate(fish);
            if (error != null) {
                ServerLogger.warn("修改鱼类校验失败 operator=" + operator + " 原因：" + error);
                OperationLogService.log(operator, "UPDATE", fish == null ? null : fish.getId(), "FAILED");
                return new Response<>(ServerConfig.BAD_REQUEST, error, null);
            }
            if (!repository.existsById(fish.getId())) {
                ServerLogger.warn("修改鱼类资料不存在 operator=" + operator + " id=" + fish.getId());
                OperationLogService.log(operator, "UPDATE", fish.getId(), "FAILED");
                return new Response<>(ServerConfig.NOT_FOUND, "鱼类资料不存在", null);
            }
            repository.update(fish);
            fileService.markDirty();
            DataVersionService.getInstance().recordChange(operator);
            ServerLogger.info("修改鱼类成功 operator=" + operator + " id=" + fish.getId());
            OperationLogService.log(operator, "UPDATE", fish.getId(), "SUCCESS");
            return new Response<>(SystemConstants.SUCCESS, "修改成功", new IdData(fish.getId()));
        }
    }

    /**
     * 删除一条鱼类资料。
     * 检查 id 存在 -> 从当前工作数据中移除 -> 标记未保存。
     * 删除失败时不能改变其他资料。
     *
     * @param id       要删除的鱼类 id
     * @param operator 操作人（clientId），用于日志记录
     */
    public Response<?> deleteFish(String id, String operator) {
        synchronized (repository) {
            if (id == null || id.trim().isEmpty()) {
                ServerLogger.warn("删除鱼类编号为空 operator=" + operator);
                OperationLogService.log(operator, "DELETE", null, "FAILED");
                return new Response<>(ServerConfig.BAD_REQUEST, "鱼类编号不能为空", null);
            }
            id = id.trim();
            if (!repository.deleteById(id)) {
                ServerLogger.warn("删除鱼类资料不存在 operator=" + operator + " id=" + id);
                OperationLogService.log(operator, "DELETE", id, "FAILED");
                return new Response<>(ServerConfig.NOT_FOUND, "鱼类资料不存在", null);
            }
            fileService.markDirty();
            DataVersionService.getInstance().recordChange(operator);
            ServerLogger.info("删除鱼类成功 operator=" + operator + " id=" + id);
            OperationLogService.log(operator, "DELETE", id, "SUCCESS");
            return new Response<>(SystemConstants.SUCCESS, "删除成功", new IdData(id));
        }
    }

    /**
     * 增删改成功响应中的 id 信息。
     */
    private static class IdData {
        private final String id;

        IdData(String id) {
            this.id = id;
        }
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
     * id 字典序排序，ASC 从小到大、DESC 从大到小，空 id 始终放在最后。
     * 项目 id 为 F0001、F0002 定长格式，字典序与数值序一致；
     * 比较时忽略首尾空格与大小写，空白 id 与 null 同样视为空。
     */
    private Comparator<Fish> idComparator(boolean asc) {
        Comparator<String> valueComparator = asc
                ? Comparator.naturalOrder()
                : Comparator.reverseOrder();
        return Comparator.comparing(fish -> normalizeId(fish.getId()),
                Comparator.nullsLast(valueComparator));
    }

    /**
     * id 排序前归一化：去除首尾空格并转小写；null 或空白 id 归一化为 null，
     * 由 nullsLast 统一放到最后。
     */
    private String normalizeId(String id) {
        if (id == null) {
            return null;
        }
        String trimmed = id.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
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
