package com.fish.client.service;

import com.fish.common.model.Fish;
import com.fish.client.network.SocketClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户端鱼类查询服务：负责按 docs/API.md 组装 QUERY 请求并解析结果。
 *
 * <p>查询字段名与服务端协议保持一致，不在此处重新定义 Fish 或协议类。</p>
 */
public class ClientFishService {

    private final SocketClient socketClient;

    public ClientFishService(SocketClient socketClient) {
        this.socketClient = socketClient;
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

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    /** 查询失败时向界面层传递的中文异常。 */
    public static class QueryException extends Exception {
        public QueryException(String message) {
            super(message);
        }
    }
}
