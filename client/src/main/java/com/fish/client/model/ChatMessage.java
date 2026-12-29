package com.fish.client.model;

/**
 * 聊天消息（客户端本地数据载体，用于界面展示，不改动 common 协议模型）。
 *
 * <p>messageId 由客户端生成并随 CHAT 请求发送，服务器广播 CHAT_MESSAGE 时原样带回；
 * 聊天面板据此对本地回显与服务器广播去重。</p>
 */
public record ChatMessage(String messageId, String nickname, String message, String sendTime) {
    public ChatMessage {
        messageId = messageId == null ? "" : messageId;
        nickname = nickname == null ? "" : nickname;
        message = message == null ? "" : message;
        sendTime = sendTime == null ? "" : sendTime;
    }

    /** 兼容无 messageId 的历史消息构造。 */
    public ChatMessage(String nickname, String message, String sendTime) {
        this("", nickname, message, sendTime);
    }
}
