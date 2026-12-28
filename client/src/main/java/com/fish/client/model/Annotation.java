package com.fish.client.model;

/** 鱼类批注（客户端本地数据载体，用于界面展示，不改动 common 协议模型）。 */
public record Annotation(String fishId, String nickname, String content, String createdAt) {
    public Annotation {
        fishId = fishId == null ? "" : fishId;
        nickname = nickname == null ? "" : nickname;
        content = content == null ? "" : content;
        createdAt = createdAt == null ? "" : createdAt;
    }
}
