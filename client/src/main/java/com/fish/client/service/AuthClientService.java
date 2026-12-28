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

/**
 * 客户端认证服务：按 docs/API.md 组装 LOGIN / LOGOUT 请求并解析响应。
 *
 * <p>用户名和密码只用于发送 LOGIN 请求，不在客户端日志记录或持久化明文密码。</p>
 */
public class AuthClientService {

    private final SocketClient socketClient;

    public AuthClientService(SocketClient socketClient) {
        this.socketClient = socketClient;
    }

    /** 登录请求，返回服务器分配的会话信息与角色权限。 */
    public LoginInfo login(String username, String password) throws AuthException {
        String cleanUsername = username == null ? "" : username.trim();
        if (cleanUsername.isEmpty() || password == null || password.isEmpty()) {
            throw new AuthException(400, "用户名和密码不能为空");
        }
        if (socketClient == null || !socketClient.isConnected()) {
            throw new AuthException(0, "请先连接服务器");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("username", cleanUsername);
        data.put("password", password);

        SocketClient.ResponseResult result = socketClient.sendRequest(MessageType.LOGIN, data);
        if (!result.success()) {
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new AuthException(0, "请先连接服务器");
            }
            throw new AuthException(result.code(), defaultMessage(result.code(), result.message(), "登录失败，请稍后重试"));
        }
        JsonElement dataElement = result.data();
        if (dataElement == null || !dataElement.isJsonObject()) {
            throw new AuthException(500, "服务器返回数据格式错误");
        }
        JsonObject object = dataElement.getAsJsonObject();
        List<String> permissions = new ArrayList<>();
        JsonElement permElement = object.get("permissions");
        if (permElement != null && permElement.isJsonArray()) {
            JsonArray array = permElement.getAsJsonArray();
            for (JsonElement item : array) {
                if (item != null && !item.isJsonNull()) {
                    permissions.add(item.getAsString());
                }
            }
        }
        return new LoginInfo(
                getString(object, "sessionId", ""),
                getString(object, "clientId", ""),
                getString(object, "username", cleanUsername),
                getString(object, "nickname", ""),
                getString(object, "role", ""),
                permissions);
    }

    /** 退出登录，销毁服务器会话（重复退出同样成功）。 */
    public String logout(String sessionId) throws AuthException {
        String cleanSessionId = sessionId == null ? "" : sessionId.trim();
        if (cleanSessionId.isEmpty()) {
            return "退出成功";
        }
        if (socketClient == null || !socketClient.isConnected()) {
            throw new AuthException(0, "请先连接服务器");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", cleanSessionId);
        SocketClient.ResponseResult result = socketClient.sendRequest(MessageType.LOGOUT, data);
        if (!result.success()) {
            if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
                throw new AuthException(0, "请先连接服务器");
            }
            throw new AuthException(result.code(), defaultMessage(result.code(), result.message(), "退出登录失败"));
        }
        return result.message() == null || result.message().isBlank()
                ? "退出成功" : result.message();
    }

    /** 根据状态码与服务器消息生成面向用户的中文提示。 */
    public static String defaultMessage(int code, String serverMessage, String fallback) {
        if (serverMessage != null && !serverMessage.isBlank()) {
            return serverMessage;
        }
        return switch (code) {
            case 400 -> "参数错误，请检查填写内容";
            case 401 -> "未登录或会话已失效，请重新登录";
            case 403 -> "当前角色没有执行该操作的权限";
            case 500 -> "服务器错误，请稍后重试";
            default -> fallback;
        };
    }

    private static String getString(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        String value = object.get(key).getAsString();
        return value.isBlank() ? fallback : value;
    }

    /** LOGIN 成功响应中的数据。 */
    public record LoginInfo(String sessionId, String clientId, String username,
                            String nickname, String role, List<String> permissions) {
    }

    /** 认证操作失败时向界面层传递的中文异常，携带服务端状态码。 */
    public static class AuthException extends Exception {
        private final int code;

        public AuthException(int code, String message) {
            super(message);
            this.code = code;
        }

        public int getCode() {
            return code;
        }
    }
}
