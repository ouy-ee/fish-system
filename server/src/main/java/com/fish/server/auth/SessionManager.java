package com.fish.server.auth;

import com.fish.server.model.Session;
import com.fish.server.model.User;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 登录会话管理。
 * LOGIN 成功后创建会话（S001、S002... 自增），保存会话编号到登录用户的映射；
 * LOGOUT、连接断开或会话过期时销毁会话，销毁后原 sessionId 不能继续调用需要权限的接口。
 * 按 clientId 记录会话，供操作日志解析用户名和角色。
 */
public class SessionManager {

    private static final SessionManager INSTANCE = new SessionManager();

    /** 自增编号，用于生成 S001、S002... 格式的 sessionId */
    private final AtomicInteger idGenerator = new AtomicInteger(0);

    /** sessionId -> 会话 */
    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    /** clientId -> sessionId，用于按连接销毁会话和日志解析用户名角色 */
    private final ConcurrentHashMap<String, String> sessionIdByClient = new ConcurrentHashMap<>();

    private SessionManager() {
    }

    public static SessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * 为用户创建会话。同一连接重复登录时先销毁该连接的旧会话。
     * 会话编号用自增计数器生成 S001、S002... 格式。
     *
     * @param clientId 登录时所在连接的 clientId，可以为 null（未 CONNECT 直接登录）
     * @param user     登录成功的用户
     * @return 新创建的会话
     */
    public synchronized Session createSession(String clientId, User user) {
        if (clientId != null) {
            destroyByClientId(clientId);
        }
        String sessionId = String.format("S%03d", idGenerator.incrementAndGet());
        Session session = new Session(sessionId, clientId, user.getUsername(), user.getNickname(), user.getRole());
        sessions.put(sessionId, session);
        if (clientId != null) {
            sessionIdByClient.put(clientId, sessionId);
        }
        return session;
    }

    /**
     * 查询有效会话：会话不存在或已过期时返回 null，过期会话同时被销毁。
     */
    public Session getValidSession(String sessionId) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            return null;
        }
        Session session = sessions.get(sessionId.trim());
        if (session == null) {
            return null;
        }
        if (session.isExpired()) {
            destroy(session.getSessionId());
            return null;
        }
        return session;
    }

    /**
     * 按 sessionId 销毁会话。不存在时静默忽略。
     */
    public synchronized void destroy(String sessionId) {
        if (sessionId == null) {
            return;
        }
        Session session = sessions.remove(sessionId.trim());
        if (session != null && session.getClientId() != null) {
            // 只清除仍指向本会话的映射，避免误删新会话
            sessionIdByClient.remove(session.getClientId(), session.getSessionId());
        }
    }

    /**
     * 按 clientId 销毁会话。客户端断开时调用，保证断开后原会话立即失效。
     */
    public synchronized void destroyByClientId(String clientId) {
        if (clientId == null) {
            return;
        }
        String sessionId = sessionIdByClient.remove(clientId);
        if (sessionId != null) {
            sessions.remove(sessionId);
        }
    }

    /**
     * 按 clientId 查询会话，供登录成功后把会话身份绑定到客户端连接。
     * 未登录或连接不存在时返回 null。
     */
    public Session getSessionByClientId(String clientId) {
        if (clientId == null) {
            return null;
        }
        String sessionId = sessionIdByClient.get(clientId);
        return sessionId == null ? null : sessions.get(sessionId);
    }

    /**
     * 按 clientId 查询会话的用户名，供操作日志解析。未登录或连接不存在时返回 null。
     */
    public String getUsername(String clientId) {
        if (clientId == null) {
            return null;
        }
        String sessionId = sessionIdByClient.get(clientId);
        Session session = sessionId == null ? null : sessions.get(sessionId);
        return session == null ? null : session.getUsername();
    }

    /**
     * 按 clientId 查询会话的角色，供操作日志解析。未登录或连接不存在时返回 null。
     */
    public String getRole(String clientId) {
        if (clientId == null) {
            return null;
        }
        String sessionId = sessionIdByClient.get(clientId);
        Session session = sessionId == null ? null : sessions.get(sessionId);
        return session == null ? null : session.getRole();
    }
}
