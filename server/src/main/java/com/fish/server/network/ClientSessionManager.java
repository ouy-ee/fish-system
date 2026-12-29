package com.fish.server.network;

import com.fish.server.model.Session;
import com.fish.server.util.ServerLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 在线客户端会话管理。
 * 负责生成自增 clientId、注册和移除在线客户端连接、绑定登录会话、广播聊天消息。
 * 每个在线客户端保存为一个 {@link ClientConnection}（clientId、sessionId、
 * username、nickname、role、writer、socket）。
 * 广播时单个客户端发送失败只移除该客户端，不影响其他客户端；
 * 向同一客户端发送时以连接输出流为锁，保证多线程同时发送消息不交叉。
 */
public class ClientSessionManager {

    private static final ClientSessionManager INSTANCE = new ClientSessionManager();

    /** 自增编号，用于生成 C001、C002... 格式的 clientId */
    private final AtomicInteger idGenerator = new AtomicInteger(0);

    /** clientId -> 客户端连接 */
    private final ConcurrentHashMap<String, ClientConnection> clients = new ConcurrentHashMap<>();

    /** sessionId -> 客户端连接，登录成功后登记，用于聊天时按会话查找真实用户身份 */
    private final ConcurrentHashMap<String, ClientConnection> bySessionId = new ConcurrentHashMap<>();

    private ClientSessionManager() {
    }

    public static ClientSessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * 注册客户端连接并生成自增 clientId，例如 C001、C002、C010。
     * clientId 由本方法分配并写回连接对象。
     *
     * @param connection 客户端连接，writer 和 socket 必须已就绪
     * @return 新生成的 clientId
     */
    public String register(ClientConnection connection) {
        String clientId = String.format("C%03d", idGenerator.incrementAndGet());
        connection.setClientId(clientId);
        clients.put(clientId, connection);
        return clientId;
    }

    /**
     * 根据 clientId 移除客户端连接；已绑定登录会话时同时清除 sessionId 映射。
     */
    public void remove(String clientId) {
        if (clientId == null) {
            return;
        }
        ClientConnection connection = clients.remove(clientId);
        if (connection != null && connection.getSessionId() != null) {
            bySessionId.remove(connection.getSessionId(), connection);
        }
    }

    /**
     * 根据 clientId 查询在线连接，不存在时返回 null。
     */
    public ClientConnection findByClientId(String clientId) {
        return clientId == null ? null : clients.get(clientId);
    }

    /**
     * 根据 sessionId 查询在线连接，未登录或连接不存在时返回 null。
     */
    public ClientConnection findBySessionId(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        return bySessionId.get(sessionId);
    }

    /**
     * 登录成功后把会话信息（sessionId、username、nickname、role）绑定到客户端连接，
     * 聊天时服务器以会话中的身份为准。同一连接重复登录时先清除旧会话映射。
     */
    public void bindLogin(String clientId, Session session) {
        if (clientId == null || session == null) {
            return;
        }
        ClientConnection connection = clients.get(clientId);
        if (connection == null) {
            return;
        }
        String oldSessionId = connection.getSessionId();
        if (oldSessionId != null && !oldSessionId.equals(session.getSessionId())) {
            bySessionId.remove(oldSessionId, connection);
        }
        connection.bindSession(session.getSessionId(), session.getUsername(),
                session.getNickname(), session.getRole());
        bySessionId.put(session.getSessionId(), connection);
    }

    /**
     * 退出登录或会话销毁后解除绑定，解除后该 sessionId 不能再用于聊天。
     */
    public void unbindSession(String sessionId) {
        if (sessionId == null) {
            return;
        }
        ClientConnection connection = bySessionId.remove(sessionId);
        if (connection != null) {
            connection.clearSession();
        }
    }

    /**
     * 向指定客户端发送一行 JSON 消息。
     * 以连接输出流为锁，保证多个线程同时向同一客户端发送时消息不交叉；
     * 发送失败时记录日志并移除该客户端，返回 false。
     */
    public boolean sendTo(String clientId, String json) {
        ClientConnection connection = clients.get(clientId);
        if (connection == null) {
            return false;
        }
        try {
            synchronized (connection.getWriter()) {
                connection.getWriter().println(json);
                connection.getWriter().flush();
            }
            return true;
        } catch (Exception e) {
            // 客户端断开导致发送失败：记录日志并移除，不影响其他客户端
            ServerLogger.warn("发送消息失败，移除客户端 clientId=" + clientId + " 异常：" + e.getMessage());
            remove(clientId);
            return false;
        }
    }

    /**
     * 向所有在线客户端广播一行 JSON 消息。
     * 单个客户端发送失败时移除该客户端并继续广播，返回发送成功的客户端数。
     */
    public int broadcast(String json) {
        int success = 0;
        for (ClientConnection connection : new ArrayList<>(clients.values())) {
            if (sendTo(connection.getClientId(), json)) {
                success++;
            }
        }
        return success;
    }

    /**
     * 返回当前所有在线客户端连接的快照。
     */
    public List<ClientConnection> getOnlineClients() {
        return new ArrayList<>(clients.values());
    }

    /**
     * 查询当前在线客户端数量。
     */
    public int getOnlineCount() {
        return clients.size();
    }

    /**
     * 查询客户端昵称，未连接或不存在时返回 null。
     */
    public String getNickname(String clientId) {
        ClientConnection connection = findByClientId(clientId);
        return connection == null ? null : connection.getNickname();
    }
}
