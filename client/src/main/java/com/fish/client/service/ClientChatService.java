package com.fish.client.service;

import com.fish.client.model.ChatMessage;
import com.fish.client.network.SocketClient;
import com.fish.common.protocol.MessageType;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 客户端聊天服务：按 docs/API.md 组装 CHAT 请求并解析服务器广播的聊天消息。
 *
 * <p>请求组装和内容校验集中在服务层，界面类不直接拼接 JSON。
 * 服务器广播 CHAT_MESSAGE 统一负责显示聊天内容，CHAT_ACK 只用于确认发送成功；
 * 客户端生成 messageId 并随请求发送，用于本地回显与广播去重。</p>
 */
public class ClientChatService {

    public static final int MAX_MESSAGE_LENGTH = 500;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final AtomicInteger MESSAGE_SEQ = new AtomicInteger(0);

    private final SocketClient socketClient;

    public ClientChatService(SocketClient socketClient) {
        this.socketClient = socketClient;
    }

    /** 生成一次消息唯一的 messageId（进程内自增 + 时间戳后缀，避免多客户端碰撞）。 */
    public static String newMessageId() {
        return "M" + System.currentTimeMillis() + "-" + MESSAGE_SEQ.incrementAndGet();
    }

    /**
     * 发送聊天消息，返回服务器确认消息。
     * 空消息或超长消息在客户端直接拦截；服务器校验失败（400/401）时抛出中文异常。
     */
    public String send(String sessionId, String messageId, String message) throws ChatException {
        String cleanSessionId = sessionId == null ? "" : sessionId.trim();
        String cleanMessage = message == null ? "" : message.trim();
        if (cleanMessage.isEmpty()) {
            throw new ChatException("聊天内容不能为空");
        }
        if (cleanMessage.length() > MAX_MESSAGE_LENGTH) {
            throw new ChatException("聊天内容不能超过 " + MAX_MESSAGE_LENGTH + " 个字符");
        }
        if (socketClient == null || !socketClient.isConnected()) {
            throw new ChatException("请先连接服务器");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("action", "SEND");
        data.put("sessionId", cleanSessionId);
        data.put("messageId", messageId == null || messageId.isBlank()
                ? newMessageId() : messageId.trim());
        data.put("content", cleanMessage);
        data.put("sendTime", now());

        SocketClient.ResponseResult result = socketClient.sendRequest(MessageType.CHAT, data, 3);
        // 服务器先广播 CHAT_MESSAGE 给所有客户端（含发送者），再单独返回 CHAT_ACK；
        // CHAT_ACK 只表示发送成功，聊天内容统一由接收监听器展示。
        if (result.success()) {
            return result.message() == null || result.message().isBlank()
                    ? "发送成功" : result.message();
        }
        if (result.failureType() == SocketClient.FailureType.TIMEOUT) {
            // 超时不再视为发送成功：网络假死时消息可能未送达服务器，
            // 视为失败并提示，避免“显示发送成功但对方收不到”的假象
            throw new ChatException("发送超时，消息可能未送达，请检查网络后重试");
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

    /** 构造本地回显的聊天消息（发送成功后立即显示，由聊天面板负责按 messageId 去重）。 */
    public static ChatMessage localMessage(String messageId, String nickname,
                                           String message, String sendTime) {
        return new ChatMessage(messageId, nickname, message,
                sendTime == null ? now() : sendTime);
    }

    /** 聊天发送失败时向界面层传递的中文异常。 */
    public static class ChatException extends Exception {
        public ChatException(String message) {
            super(message);
        }
    }
}
