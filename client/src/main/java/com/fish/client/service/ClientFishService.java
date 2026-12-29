package com.fish.client.service;

import com.fish.client.model.FishDetail;
import com.fish.client.network.SocketClient;
import com.fish.client.util.ImageLoader;
import com.fish.common.model.Fish;
import com.fish.common.protocol.MessageType;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 客户端鱼类业务服务：负责按 docs/API.md 组装 QUERY / ADD / UPDATE / DELETE 请求并解析结果。
 *
 * <p>请求组装和字段校验集中在服务层，界面类不直接拼接 JSON，也不重新定义 Fish 或协议类。
 * ADD / UPDATE / DELETE 为受权限保护接口，data 中携带当前登录会话的 sessionId，
 * 由服务器校验会话和角色权限。</p>
 */
public class ClientFishService {

    private static final Gson GSON = new Gson();

    private final SocketClient socketClient;
    private final Supplier<String> sessionIdSupplier;

    public ClientFishService(SocketClient socketClient) {
        this(socketClient, () -> "");
    }

    /** 使用动态 sessionId 提供者构造，保证权限请求始终携带最新会话编号。 */
    public ClientFishService(SocketClient socketClient, Supplier<String> sessionIdSupplier) {
        this.socketClient = socketClient;
        this.sessionIdSupplier = sessionIdSupplier == null ? () -> "" : sessionIdSupplier;
    }

    /**
     * 按组合条件查询鱼类资料。空字符串表示不限制该条件。
     *
     * @throws QueryException 未连接、参数错误或服务端异常时抛出，携带面向用户的中文提示
     */
    public List<Fish> query(String keyword, String family, String habitat,
                            String sortField, String sortOrder) throws QueryException {
        if (socketClient == null || !socketClient.isConnected()) {
            throw new QueryException("请先连接服务器");
        }

        Map<String, Object> condition = new LinkedHashMap<>();
        condition.put("keyword", normalize(keyword));
        condition.put("family", normalize(family));
        condition.put("habitat", normalize(habitat));
        condition.put("sortField", normalize(sortField));
        condition.put("sortOrder", normalize(sortOrder));

        SocketClient.QueryResult result = socketClient.query(condition);
        if (!result.success()) {
            String message = result.message() == null || result.message().isBlank()
                    ? "查询失败，请稍后重试" : result.message();
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new QueryException("请先连接服务器");
            }
            throw new QueryException(message);
        }
        return result.fishList();
    }

    /**
     * 刷新获取服务器当前完整最新数据（REFRESH）。
     * 按 docs/API.md，成功响应 data 为 {@code {dataVersion, lastModifiedBy, lastModifiedAt, recordCount, fishList}}。
     */
    public List<Fish> refresh() throws QueryException {
        return refreshDetailed().fishList();
    }

    /**
     * 刷新并携带数据版本与最后修改信息，供界面展示“刷新成功，当前共 N 条资料 / 最后修改：…”。
     */
    public RefreshResult refreshDetailed() throws QueryException {
        if (socketClient == null || !socketClient.isConnected()) {
            throw new QueryException("请先连接服务器");
        }
        SocketClient.ResponseResult result = socketClient.sendRequest(
                MessageType.REFRESH, new LinkedHashMap<>());
        if (!result.success()) {
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new QueryException("请先连接服务器");
            }
            throw new QueryException(result.message() == null || result.message().isBlank()
                    ? "刷新失败，请稍后重试" : result.message());
        }
        JsonElement data = result.data();
        JsonElement fishArray = null;
        String lastModifiedBy = "";
        String lastModifiedAt = "";
        long dataVersion = 0;
        if (data != null && data.isJsonObject()) {
            JsonObject object = data.getAsJsonObject();
            if (object.has("fishList") && object.get("fishList").isJsonArray()) {
                fishArray = object.get("fishList");
            }
            lastModifiedBy = getAsString(object, "lastModifiedBy");
            lastModifiedAt = getAsString(object, "lastModifiedAt");
            if (object.has("dataVersion") && !object.get("dataVersion").isJsonNull()) {
                try {
                    dataVersion = object.get("dataVersion").getAsLong();
                } catch (RuntimeException ignored) {
                    dataVersion = 0;
                }
            }
        } else if (data != null && data.isJsonArray()) {
            // 兼容旧版直接返回数组的服务端
            fishArray = data;
        }
        if (fishArray == null) {
            throw new QueryException("服务器返回数据格式错误");
        }
        List<Fish> fishList = GSON.fromJson(fishArray, new TypeToken<List<Fish>>() {}.getType());
        List<Fish> safeList = fishList == null ? Collections.emptyList() : fishList;
        return new RefreshResult(safeList, dataVersion, lastModifiedBy, lastModifiedAt);
    }

    private static String getAsString(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }
        String value = object.get(key).getAsString();
        return value == null ? "" : value.trim();
    }

    /** REFRESH 响应数据：鱼类列表与最后修改信息。 */
    public record RefreshResult(List<Fish> fishList, long dataVersion,
                                String lastModifiedBy, String lastModifiedAt) {
    }

    /**
     * 按 id 获取鱼类详情（GET_DETAIL）。
     * 按 docs/API.md，成功响应 data 在鱼类八字段之外附带受控图片相对路径 imagePath
     * （图片不存在时为 null），客户端只接受位于 images 目录内的安全相对路径。
     */
    public FishDetail getDetail(String id) throws QueryException {
        String normalizedId = normalize(id);
        if (normalizedId.isEmpty()) {
            throw new QueryException("鱼类编号不能为空");
        }
        if (socketClient == null || !socketClient.isConnected()) {
            throw new QueryException("请先连接服务器");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", normalizedId);
        SocketClient.ResponseResult result = socketClient.sendRequest(MessageType.GET_DETAIL, data);
        if (!result.success()) {
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new QueryException("请先连接服务器");
            }
            throw new QueryException(result.message() == null || result.message().isBlank()
                    ? "获取详情失败" : result.message());
        }
        JsonElement dataElement = result.data();
        if (dataElement == null || !dataElement.isJsonObject()) {
            throw new QueryException("服务器返回数据格式错误");
        }
        JsonObject object = dataElement.getAsJsonObject();
        Fish fish = GSON.fromJson(object, Fish.class);
        if (fish == null || normalize(fish.getId()).isEmpty()) {
            throw new QueryException("服务器返回数据格式错误");
        }
        String imagePath = null;
        JsonElement imageElement = object.get("imagePath");
        if (imageElement != null && !imageElement.isJsonNull()) {
            String candidate = imageElement.getAsString();
            // 只接受服务器生成的受控相对路径，拒绝任意绝对路径或路径穿越
            if (ImageLoader.isSafeRelativeImagePath(candidate)) {
                imagePath = candidate.trim();
            }
        }
        return new FishDetail(fish, imagePath);
    }

    /**
     * 新增鱼类资料。提交前做客户端基本校验，最终校验由服务器完成。
     *
     * @throws CrudException 未连接、参数非法或服务端返回错误时抛出，携带状态码与中文提示
     */
    public void addFish(Fish fish) throws CrudException {
        Fish normalized = validateAndNormalize(fish);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fish", normalized);
        executeMutation(MessageType.ADD, data, "新增失败");
    }

    /**
     * 修改鱼类资料。id 只用于定位，不允许修改。
     *
     * @throws CrudException 未连接、参数非法或服务端返回错误时抛出
     */
    public void updateFish(Fish fish) throws CrudException {
        Fish normalized = validateAndNormalize(fish);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fish", normalized);
        executeMutation(MessageType.UPDATE, data, "修改失败");
    }

    /**
     * 删除鱼类资料。
     *
     * @throws CrudException 未连接、参数非法或服务端返回错误时抛出
     */
    public void deleteFish(String id) throws CrudException {
        String normalizedId = normalize(id);
        if (normalizedId.isEmpty()) {
            throw new CrudException(400, "鱼类编号不能为空");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", normalizedId);
        executeMutation(MessageType.DELETE, data, "删除失败");
    }

    private void executeMutation(MessageType type, Map<String, Object> data,
                                 String fallbackMessage) throws CrudException {
        if (socketClient == null || !socketClient.isConnected()) {
            throw new CrudException(0, "请先连接服务器");
        }
        Map<String, Object> payload = new LinkedHashMap<>(data);
        String sessionId = sessionIdSupplier.get();
        payload.put("sessionId", sessionId == null ? "" : sessionId.trim());
        SocketClient.MutationResult result = socketClient.sendMutation(type, payload);
        if (result.success()) {
            return;
        }
        String message = result.message() == null || result.message().isBlank()
                ? fallbackMessage : result.message();
        if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
            throw new CrudException(0, "请先连接服务器");
        }
        throw new CrudException(result.code(), message);
    }

    /**
     * 客户端基本校验并规范化 Fish 字段：字符串去首尾空格，id 与中文名必填，
     * maxLengthCm 为 null 或合法非负数。
     */
    private Fish validateAndNormalize(Fish fish) throws CrudException {
        if (fish == null) {
            throw new CrudException(400, "请填写鱼类资料");
        }
        String id = normalize(fish.getId());
        if (id.isEmpty()) {
            throw new CrudException(400, "鱼类编号不能为空");
        }
        String nameCn = normalize(fish.getNameCn());
        if (nameCn.isEmpty()) {
            throw new CrudException(400, "中文名不能为空");
        }
        Double maxLengthCm = fish.getMaxLengthCm();
        if (maxLengthCm != null && (maxLengthCm.isNaN() || maxLengthCm.isInfinite() || maxLengthCm < 0)) {
            throw new CrudException(400, "最大体长必须是非负数");
        }

        Fish normalized = new Fish();
        normalized.setId(id);
        normalized.setNameCn(nameCn);
        normalized.setScientificName(emptyToNull(normalize(fish.getScientificName())));
        normalized.setFamily(emptyToNull(normalize(fish.getFamily())));
        normalized.setHabitat(emptyToNull(normalize(fish.getHabitat())));
        normalized.setMaxLengthCm(maxLengthCm);
        normalized.setSourceRef(emptyToNull(normalize(fish.getSourceRef())));
        normalized.setDescription(emptyToNull(normalize(fish.getDescription())));
        return normalized;
    }

    private static String emptyToNull(String value) {
        return value.isEmpty() ? null : value;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    /** 查询失败时向界面层传递的中文异常。 */
    public static class QueryException extends Exception {
        public QueryException(String message) {
            super(message);
        }
    }

    /** 增删改失败时向界面层传递的异常，携带服务端状态码（0 表示本地校验/未连接）。 */
    public static class CrudException extends Exception {
        private final int code;

        public CrudException(int code, String message) {
            super(message);
            this.code = code;
        }

        public int getCode() {
            return code;
        }
    }
}
