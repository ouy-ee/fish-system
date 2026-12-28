package com.fish.server.model;

import com.fish.server.config.ServerConfig;

import java.time.LocalDateTime;

/**
 * 登录会话模型。
 * LOGIN 成功后由 SessionManager 创建，保存会话编号和登录用户信息；
 * 会话超过有效期或客户端断开后自动失效。
 */
public class Session {

    /** 会话编号，S001、S002... 自增生成 */
    private final String sessionId;
    /** 登录时所在连接的 clientId，未 CONNECT 直接登录时为 null */
    private final String clientId;
    /** 登录用户名 */
    private final String username;
    /** 用户昵称 */
    private final String nickname;
    /** 用户角色：USER 或 ADMIN */
    private final String role;
    /** 会话创建时间，用于判断是否过期 */
    private final LocalDateTime createdAt;

    public Session(String sessionId, String clientId, String username, String nickname, String role) {
        this.sessionId = sessionId;
        this.clientId = clientId;
        this.username = username;
        this.nickname = nickname;
        this.role = role;
        this.createdAt = LocalDateTime.now();
    }

    public String getSessionId() {
        return sessionId;
    }

    public String getClientId() {
        return clientId;
    }

    public String getUsername() {
        return username;
    }

    public String getNickname() {
        return nickname;
    }

    public String getRole() {
        return role;
    }

    /**
     * 会话是否超过有效期。
     */
    public boolean isExpired() {
        return createdAt.plusHours(ServerConfig.SESSION_TIMEOUT_HOURS).isBefore(LocalDateTime.now());
    }
}
