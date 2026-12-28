package com.fish.client.model;

/** 聊天消息（客户端本地数据载体，用于界面展示，不改动 common 协议模型）。 */
public record ChatMessage(String nickname, String message, String sendTime) {
    public ChatMessage {
        nickname = nickname == null ? "" : nickname;
        message = message == null ? "" : message;
        sendTime = sendTime == null ? "" : sendTime;
    }
}
