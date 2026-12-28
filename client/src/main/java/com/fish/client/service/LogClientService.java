package com.fish.client.service;

import com.fish.client.network.SocketClient;
import com.fish.common.protocol.MessageType;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 管理员服务器日志查询服务：按 docs/API.md 组装 VIEW_LOGS 请求并解析分页结果。
 *
 * <p>VIEW_LOGS 仅 ADMIN 可调用；权限校验由服务器完成，客户端只在 data 中携带 sessionId。</p>
 */
public class LogClientService {

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 200;

    private final Supplier<SocketClient> socketClientSupplier;
    private final Supplier<String> sessionIdSupplier;

    public LogClientService(SocketClient socketClient, Supplier<String> sessionIdSupplier) {
        this(() -> socketClient, sessionIdSupplier);
    }

    public LogClientService(Supplier<SocketClient> socketClientSupplier,
                            Supplier<String> sessionIdSupplier) {
        this.socketClientSupplier = socketClientSupplier;
        this.sessionIdSupplier = sessionIdSupplier;
    }

    /** 按日期（yyyy-MM-dd，可空）和关键词（可空）分页查询服务器日志。 */
    public LogPage queryLogs(String date, String keyword, int page, int pageSize) throws LogException {
        SocketClient client = socketClientSupplier == null ? null : socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            throw new LogException(0, "请先连接服务器");
        }
        if (page <= 0 || pageSize <= 0) {
            throw new LogException(400, "页码和每页条数必须为正整数");
        }
        String cleanDate = date == null ? "" : date.trim();
        String cleanKeyword = keyword == null ? "" : keyword.trim();
        String sessionId = sessionIdSupplier == null ? "" : sessionIdSupplier.get();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", sessionId == null ? "" : sessionId.trim());
        data.put("date", cleanDate);
        data.put("keyword", cleanKeyword);
        data.put("page", page);
        data.put("pageSize", Math.min(pageSize, MAX_PAGE_SIZE));

        SocketClient.ResponseResult result = client.sendRequest(MessageType.VIEW_LOGS, data);
        if (!result.success()) {
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new LogException(0, "请先连接服务器");
            }
            throw new LogException(result.code(),
                    AuthClientService.defaultMessage(result.code(), result.message(), "日志查询失败"));
        }
        JsonElement dataElement = result.data();
        if (dataElement == null || !dataElement.isJsonObject()) {
            throw new LogException(500, "服务器返回数据格式错误");
        }
        JsonObject object = dataElement.getAsJsonObject();
        List<String> records = new ArrayList<>();
        JsonElement recordsElement = object.get("records");
        if (recordsElement != null && recordsElement.isJsonArray()) {
            JsonArray array = recordsElement.getAsJsonArray();
            for (JsonElement item : array) {
                if (item != null && !item.isJsonNull()) {
                    records.add(item.getAsString());
                }
            }
        }
        int total = getInt(object, "total", 0);
        int actualPage = getInt(object, "page", page);
        int actualPageSize = getInt(object, "pageSize", pageSize);
        return new LogPage(total, actualPage, actualPageSize, records);
    }

    private static int getInt(JsonObject object, String key, int fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return object.get(key).getAsInt();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** VIEW_LOGS 分页结果。 */
    public record LogPage(int total, int page, int pageSize, List<String> records) {
        public int totalPages() {
            return pageSize <= 0 ? 1 : Math.max(1, (int) Math.ceil((double) total / pageSize));
        }
    }

    /** 日志查询失败时向界面层传递的中文异常，携带服务端状态码。 */
    public static class LogException extends Exception {
        private final int code;

        public LogException(int code, String message) {
            super(message);
            this.code = code;
        }

        public int getCode() {
            return code;
        }
    }
}
