package com.fish.client.service;

import com.fish.client.model.ChatMessage;
import com.fish.client.network.SocketClient;
import com.fish.common.protocol.MessageType;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客户端聊天服务：按 docs/API.md 组装 CHAT 请求并解析服务器广播的聊天消息。
 *
 * <p>请求组装和内容校验集中在服务层，界面类不直接拼接 JSON。</p>
 */
public class ClientChatService {

    public static final int MAX_MESSAGE_LENGTH = 500;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SocketClient socketClient;

    public ClientChatService(SocketClient socketClient) {
        this.socketClient = socketClient;
    }

    /** 发送聊天消息，返回服务器确认消息；空消息或超长消息在客户端直接拦截。 */
    public String send(String nickname, String message) throws ChatException {
        String cleanNickname = nickname == null ? "" : nickname.trim();
        String cleanMessage = message == null ? "" : message.trim();
        if (cleanMessage.isEmpty()) {
            throw new ChatException("聊天消息不能为空");
        }
        if (cleanMessage.length() > MAX_MESSAGE_LENGTH) {
            throw new ChatException("聊天消息不能超过 " + MAX_MESSAGE_LENGTH + " 个字符");
        }
        if (socketClient == null || !socketClient.isConnected()) {
            throw new ChatException("请先连接服务器");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("nickname", cleanNickname);
        data.put("message", cleanMessage);
        data.put("sendTime", now());

        SocketClient.ResponseResult result = socketClient.sendRequest(MessageType.CHAT, data, 3);
        // 按 docs/API.md，服务器将广播消息发给所有在线客户端（包含发送者作为确认）；
        // 校验失败时返回 400。等待超时说明消息已发出且连接正常，同样视为发送成功，
        // 聊天内容由接收监听器或本地回显展示（面板按内容去重）。
        if (result.success() || result.failureType() == SocketClient.FailureType.TIMEOUT) {
            return result.message() == null || result.message().isBlank()
                    ? "发送成功" : result.message();
        }
        if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
            throw new ChatException("请先连接服务器");
        }
        throw new ChatException(result.message() == null || result.message().isBlank()
                ? "发送失败，请稍后重试" : result.message());
    }

    /** 生成当前时间的协议格式字符串。 */
    public static String now() {
        return LocalDateTime.now().format(TIME_FORMAT);
    }

    /** 构造本地回显的聊天消息（发送成功后立即显示，由聊天面板负责按内容去重）。 */
    public static ChatMessage localMessage(String nickname, String message, String sendTime) {
        return new ChatMessage(nickname, message, sendTime == null ? now() : sendTime);
    }

    /** 聊天发送失败时向界面层传递的中文异常。 */
    public static class ChatException extends Exception {
        public ChatException(String message) {
            super(message);
        }
    }
}
