package com.fish.common.model;

/**
 * 鱼类批注。
 * 按 fishId 关联鱼类资料，保存作者和添加时间。
 */
public class Annotation {
    private String fishId;
    private String nickname;
    private String content;
    private String createdAt;

    public String getFishId() {
        return fishId;
    }

    public void setFishId(String fishId) {
        this.fishId = fishId;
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

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
