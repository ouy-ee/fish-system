package com.fish.server.service;

import com.fish.common.constant.SystemConstants;
import com.fish.common.model.ChatMessage;
import com.fish.common.protocol.Response;
import com.fish.server.auth.SessionManager;
import com.fish.server.config.ServerConfig;
import com.fish.server.model.Session;
import com.fish.server.network.ClientConnection;
import com.fish.server.network.ClientSessionManager;
import com.fish.server.util.OperationLogService;
import com.fish.server.util.ServerLogger;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 聊天服务。
 * 处理流程：校验 sessionId -> 从会话获取真实用户信息 -> 校验聊天内容
 * -> 生成 CHAT_MESSAGE 广播给所有在线客户端 -> 给发送者返回 CHAT_ACK -> 写入聊天日志。
 * 广播消息由服务器主动推送给所有在线客户端（包含发送者）；
 * CHAT_ACK 只用于确认发送成功，聊天内容统一由 CHAT_MESSAGE 负责显示。
 * 身份信息（senderId、username、nickname）一律取自服务器登录会话，不信任客户端传入值。
 */
public class ChatService {

    /** 聊天消息最大长度 */
    public static final int MAX_MESSAGE_LENGTH = 500;

    /** 广播消息 data 中的事件类型：服务器主动推送的聊天消息 */
    public static final String EVENT_CHAT_MESSAGE = "CHAT_MESSAGE";

    /** 发送确认 data 中的事件类型：只表示发送成功，不用于显示聊天内容 */
    public static final String EVENT_CHAT_ACK = "CHAT_ACK";

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    /** 服务器生成 messageId 的自增序号，M001、M002...，仅客户端未提供时使用 */
    private final AtomicInteger messageSeq = new AtomicInteger(0);

    private final ClientSessionManager sessionManager;
    private final SessionManager authSessionManager;

    public ChatService(ClientSessionManager sessionManager, SessionManager authSessionManager) {
        this.sessionManager = sessionManager;
        this.authSessionManager = authSessionManager;
    }

    /**
     * 处理一条 CHAT 发送请求：校验会话和内容，广播 CHAT_MESSAGE 并返回 CHAT_ACK。
     * 返回的响应直接交给 ClientHandler 发给发送者：
     * sessionId 无效返回 401，内容为空或超长返回 400，成功返回 200 CHAT_ACK。
     *
     * @param sessionId 发送者登录会话编号，服务器据此获取真实用户身份
     * @param messageId 客户端提供的消息编号，为空时由服务器生成
     * @param content   消息内容
     * @param sendTime  客户端提供的发送时间，为空时由服务器生成
     */
    public Response<?> sendChatMessage(String sessionId, String messageId, String content, String sendTime) {
        // 1. 校验 sessionId：无效或已过期返回 401
        Session session = authSessionManager.getValidSession(sessionId);
        if (session == null) {
            ServerLogger.warn("聊天消息 sessionId 无效或已过期");
            OperationLogService.logDenied(null, null, null, "CHAT", "未登录或会话已失效");
            return new Response<>(ServerConfig.UNAUTHORIZED, "未登录或会话已失效，请重新登录", null);
        }

        // 2. 根据会话查找在线连接，获取真实用户身份；连接已断开返回 401
        ClientConnection connection = sessionManager.findBySessionId(session.getSessionId());
        if (connection == null) {
            ServerLogger.warn("聊天消息发送者不在线 username=" + session.getUsername());
            OperationLogService.logDenied(session.getClientId(), session.getUsername(), session.getRole(),
                    "CHAT", "发送者连接已断开");
            return new Response<>(ServerConfig.UNAUTHORIZED, "发送者连接已断开，请重新登录", null);
        }

        // 3. 校验聊天内容：不能为空，不能超过 500 个字符
        if (content == null || content.trim().isEmpty()) {
            OperationLogService.log(connection.getClientId(), "CHAT", null, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, "聊天内容不能为空", null);
        }
        content = content.trim();
        if (content.length() > MAX_MESSAGE_LENGTH) {
            OperationLogService.log(connection.getClientId(), "CHAT", null, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST,
                    "聊天内容不能超过 " + MAX_MESSAGE_LENGTH + " 个字符", null);
        }

        // 4. messageId 客户端未提供时由服务器生成，保证一次消息唯一
        if (messageId == null || messageId.trim().isEmpty()) {
            messageId = String.format("M%03d", messageSeq.incrementAndGet());
        } else {
            messageId = messageId.trim();
        }

        // 5. sendTime 客户端未提供时由服务器生成
        if (sendTime == null || sendTime.trim().isEmpty()) {
            sendTime = TIME_FORMAT.format(LocalDateTime.now());
        } else {
            sendTime = sendTime.trim();
        }

        // 6. 生成 CHAT_MESSAGE：身份信息取自服务器会话，客户端不能伪造
        ChatMessage chatMessage = new ChatMessage();
        chatMessage.setEvent(EVENT_CHAT_MESSAGE);
        chatMessage.setMessageId(messageId);
        chatMessage.setSenderId(connection.getClientId());
        chatMessage.setUsername(session.getUsername());
        chatMessage.setNickname(session.getNickname());
        chatMessage.setContent(content);
        chatMessage.setSendTime(sendTime);

        // 7. 广播给所有在线客户端（包含发送者）；单个客户端失败由 ClientSessionManager 移除并继续
        Response<ChatMessage> broadcast = new Response<>(SystemConstants.SUCCESS, "收到聊天消息", chatMessage);
        int sent = sessionManager.broadcast(GSON.toJson(broadcast));

        // 8. 写入聊天日志：记录发送者、时间和消息内容
        ServerLogger.info("聊天消息广播成功 senderId=" + connection.getClientId()
                + " username=" + session.getUsername() + " messageId=" + messageId
                + " sendTime=" + sendTime + " 在线客户端 " + sessionManager.getOnlineCount()
                + " 个，成功发送 " + sent + " 个");
        OperationLogService.log(connection.getClientId(), "CHAT", null, "SUCCESS");

        // 9. 给发送者返回 CHAT_ACK，只用于确认发送成功
        return new Response<>(SystemConstants.SUCCESS, "发送成功", new ChatAckData(EVENT_CHAT_ACK, messageId));
    }

    /**
     * CHAT_ACK 响应数据：事件类型和消息编号，字段顺序与协议文档保持一致。
     */
    private static class ChatAckData {
        private final String event;
        private final String messageId;

        ChatAckData(String event, String messageId) {
            this.event = event;
            this.messageId = messageId;
        }
    }
}
