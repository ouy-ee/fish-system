package com.fish.common.model;

/**
 * 聊天消息。
 * 服务器广播时 type 为 CHAT_MESSAGE，客户端接收线程根据 type 区分事件消息。
 */
public class ChatMessage {
    private String type;
    private String nickname;
    private String message;
    private String sendTime;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getSendTime() {
        return sendTime;
    }

    public void setSendTime(String sendTime) {
        this.sendTime = sendTime;
    }
}
