package com.fish.common.model;

/**
 * 聊天广播消息（服务器主动推送给所有在线客户端）。
 * data 中 event 为 CHAT_MESSAGE，客户端接收线程根据 event 区分异步事件；
 * 身份字段（senderId、username、nickname）由服务器根据登录会话填写，客户端不能伪造。
 * 字段顺序与协议文档保持一致：event、messageId、senderId、username、nickname、content、sendTime。
 */
public class ChatMessage {
    private String event;
    private String messageId;
    private String senderId;
    private String username;
    private String nickname;
    private String content;
    private String sendTime;

    public String getEvent() {
        return event;
    }

    public void setEvent(String event) {
        this.event = event;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getSendTime() {
        return sendTime;
    }

    public void setSendTime(String sendTime) {
        this.sendTime = sendTime;
    }
}
