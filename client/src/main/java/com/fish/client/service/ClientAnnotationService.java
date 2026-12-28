package com.fish.client.service;

import com.fish.client.model.Annotation;
import com.fish.client.network.SocketClient;
import com.fish.common.protocol.MessageType;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 客户端鱼类批注服务：严格按 docs/API.md 组装 ANNOTATION 请求。
 *
 * <p>添加批注发送 {@code {action:"ADD", fishId, nickname, content, createdAt}}；
 * 查询批注发送 {@code {action:"LIST", fishId}}。成功响应的 data 为
 * {@code {fishId, annotations:[{fishId, nickname, content, createdAt}]}}，
 * 批注保存在服务器内存中，按 fishId 关联，因此不同客户端都能查到同一鱼类的批注。</p>
 */
public class ClientAnnotationService {

    private static final String ACTION_ADD = "ADD";
    private static final String ACTION_LIST = "LIST";

    private final Supplier<SocketClient> socketClientSupplier;

    public ClientAnnotationService(SocketClient socketClient) {
        this(() -> socketClient);
    }

    /** 使用动态客户端提供者构造，便于面板在不同连接间复用同一服务实例。 */
    public ClientAnnotationService(Supplier<SocketClient> socketClientSupplier) {
        this.socketClientSupplier = socketClientSupplier;
    }

    private SocketClient connectedClient() throws AnnotationException {
        SocketClient client = socketClientSupplier == null ? null : socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            throw new AnnotationException("请先连接服务器");
        }
        return client;
    }

    /** 为指定鱼类添加批注，成功后返回服务器提示信息。 */
    public String addAnnotation(String fishId, String nickname, String content) throws AnnotationException {
        String cleanFishId = fishId == null ? "" : fishId.trim();
        String cleanNickname = nickname == null ? "" : nickname.trim();
        String cleanContent = content == null ? "" : content.trim();
        if (cleanFishId.isEmpty()) {
            throw new AnnotationException("请先选择一条鱼类资料");
        }
        if (cleanNickname.isEmpty()) {
            throw new AnnotationException("昵称不能为空");
        }
        if (cleanContent.isEmpty()) {
            throw new AnnotationException("批注内容不能为空");
        }
        SocketClient client = connectedClient();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("action", ACTION_ADD);
        data.put("fishId", cleanFishId);
        data.put("nickname", cleanNickname);
        data.put("content", cleanContent);
        data.put("createdAt", ClientChatService.now());

        SocketClient.ResponseResult result = client.sendRequest(MessageType.ANNOTATION, data);
        if (!result.success()) {
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new AnnotationException("请先连接服务器");
            }
            throw new AnnotationException(result.message() == null || result.message().isBlank()
                    ? "添加批注失败" : result.message());
        }
        return result.message() == null || result.message().isBlank()
                ? "添加批注成功" : result.message();
    }

    /** 从服务器查询指定鱼类的全部批注，只返回该 fishId 的批注。 */
    public List<Annotation> listAnnotations(String fishId) throws AnnotationException {
        String cleanFishId = fishId == null ? "" : fishId.trim();
        if (cleanFishId.isEmpty()) {
            throw new AnnotationException("请先选择一条鱼类资料");
        }
        SocketClient client = connectedClient();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("action", ACTION_LIST);
        data.put("fishId", cleanFishId);

        SocketClient.ResponseResult result = client.sendRequest(MessageType.ANNOTATION, data);
        if (!result.success()) {
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new AnnotationException("请先连接服务器");
            }
            throw new AnnotationException(result.message() == null || result.message().isBlank()
                    ? "查询批注失败" : result.message());
        }
        return parseAnnotations(result.data(), cleanFishId);
    }

    private List<Annotation> parseAnnotations(JsonElement dataElement, String expectedFishId)
            throws AnnotationException {
        if (dataElement == null || !dataElement.isJsonObject()) {
            throw new AnnotationException("服务器返回数据格式错误");
        }
        JsonObject object = dataElement.getAsJsonObject();
        if (!object.has("annotations") || !object.get("annotations").isJsonArray()) {
            throw new AnnotationException("服务器返回数据格式错误");
        }
        JsonArray array = object.getAsJsonArray("annotations");
        List<Annotation> result = new ArrayList<>();
        for (JsonElement element : array) {
            if (element == null || !element.isJsonObject()) {
                continue;
            }
            JsonObject item = JsonParser.parseString(element.toString()).getAsJsonObject();
            String fishId = getString(item, "fishId", expectedFishId);
            // 批注按 fishId 关联，只显示当前鱼类的批注
            if (!expectedFishId.equals(fishId)) {
                continue;
            }
            result.add(new Annotation(
                    fishId,
                    getString(item, "nickname", ""),
                    getString(item, "content", ""),
                    getString(item, "createdAt", "")));
        }
        return Collections.unmodifiableList(result);
    }

    private static String getString(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        String value = object.get(key).getAsString();
        return value.isBlank() ? fallback : value;
    }

    /** 批注操作失败时向界面层传递的中文异常。 */
    public static class AnnotationException extends Exception {
        public AnnotationException(String message) {
            super(message);
        }
    }
}
