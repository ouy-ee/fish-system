package com.fish.server.service;

import com.fish.common.constant.SystemConstants;
import com.fish.common.model.ChatMessage;
import com.fish.common.protocol.Response;
import com.fish.server.network.ClientSessionManager;
import com.fish.server.util.OperationLogService;
import com.fish.server.util.ServerLogger;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 聊天服务。
 * 负责校验聊天内容、生成广播消息、记录聊天日志，
 * 并调用 ClientSessionManager 广播给所有在线客户端（包含发送者）。
 */
public class ChatService {

    /** 聊天消息最大长度 */
    public static final int MAX_MESSAGE_LENGTH = 500;

    /** 广播消息 data 中的事件类型，客户端接收线程根据它区分异步消息 */
    public static final String TYPE_CHAT_MESSAGE = "CHAT_MESSAGE";

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private final ClientSessionManager sessionManager;

    public ChatService(ClientSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    /**
     * 校验并广播一条聊天消息。校验通过时广播给所有在线客户端（包含发送者），
     * 发送者以广播消息作为服务器确认；返回 null 表示成功，非 null 表示错误信息。
     *
     * @param clientId 发送者 clientId，用于日志记录
     * @param nickname 发送者昵称（服务器以 CONNECT 登记的为准）
     * @param message  消息内容
     * @param sendTime 客户端提供的发送时间，为空时由服务器生成
     */
    public String sendChatMessage(String clientId, String nickname, String message, String sendTime) {
        // 消息内容不能为空
        if (message == null || message.trim().isEmpty()) {
            OperationLogService.log(clientId, "CHAT", null, "FAILED");
            return "聊天消息不能为空";
        }
        message = message.trim();
        // 消息长度限制 500 个字符
        if (message.length() > MAX_MESSAGE_LENGTH) {
            OperationLogService.log(clientId, "CHAT", null, "FAILED");
            return "聊天消息不能超过 " + MAX_MESSAGE_LENGTH + " 个字符";
        }
        if (nickname == null || nickname.trim().isEmpty()) {
            OperationLogService.log(clientId, "CHAT", null, "FAILED");
            return "昵称不能为空";
        }
        if (sendTime == null || sendTime.trim().isEmpty()) {
            sendTime = TIME_FORMAT.format(LocalDateTime.now());
        }

        // 生成广播消息：data 中带 type=CHAT_MESSAGE，客户端接收线程据此分发
        ChatMessage chatMessage = new ChatMessage();
        chatMessage.setType(TYPE_CHAT_MESSAGE);
        chatMessage.setNickname(nickname.trim());
        chatMessage.setMessage(message);
        chatMessage.setSendTime(sendTime.trim());

        Response<ChatMessage> response = new Response<>(SystemConstants.SUCCESS, "收到聊天消息", chatMessage);
        sessionManager.broadcast(GSON.toJson(response));

        ServerLogger.info("聊天消息广播成功 clientId=" + clientId + " nickname=" + nickname + " 在线客户端 " + sessionManager.getOnlineCount() + " 个");
        OperationLogService.log(clientId, "CHAT", null, "SUCCESS");
        return null;
    }
}
