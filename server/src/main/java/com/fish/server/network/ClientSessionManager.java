package com.fish.server.network;

import com.fish.server.util.ServerLogger;

import java.io.PrintWriter;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 在线客户端会话管理。
 * 负责生成自增 clientId、注册和移除在线客户端、广播聊天消息。
 * 广播时单个客户端发送失败只移除该客户端，不影响其他客户端。
 */
public class ClientSessionManager {

    private static final ClientSessionManager INSTANCE = new ClientSessionManager();

    /** 自增编号，用于生成 C001、C002... 格式的 clientId */
    private final AtomicInteger idGenerator = new AtomicInteger(0);

    /** clientId -> 客户端会话（输出流和昵称） */
    private final ConcurrentHashMap<String, Session> clients = new ConcurrentHashMap<>();

    private ClientSessionManager() {
    }

    public static ClientSessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * 客户端会话：输出流和 CONNECT 时登记的昵称。
     */
    private static class Session {
        private final PrintWriter writer;
        private final String nickname;

        Session(PrintWriter writer, String nickname) {
            this.writer = writer;
            this.nickname = nickname;
        }
    }

    /**
     * 注册客户端并生成自增 clientId，例如 C001、C002、C010。
     *
     * @param writer   客户端的输出流
     * @param nickname 客户端 CONNECT 时登记的昵称
     * @return 新生成的 clientId
     */
    public String register(PrintWriter writer, String nickname) {
        String clientId = String.format("C%03d", idGenerator.incrementAndGet());
        clients.put(clientId, new Session(writer, nickname));
        return clientId;
    }

    /**
     * 根据 clientId 移除客户端。
     */
    public void remove(String clientId) {
        if (clientId != null) {
            clients.remove(clientId);
        }
    }

    /**
     * 查询客户端是否在线。
     */
    public boolean isOnline(String clientId) {
        return clientId != null && clients.containsKey(clientId);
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
        Session session = clientId == null ? null : clients.get(clientId);
        return session == null ? null : session.nickname;
    }

    /**
     * 向所有在线客户端广播一行 JSON 消息。
     * 单个客户端发送失败时记录日志并移除该客户端，不影响其他客户端。
     */
    public void broadcast(String message) {
        for (String clientId : clients.keySet()) {
            Session session = clients.get(clientId);
            if (session == null) {
                continue;
            }
            try {
                session.writer.println(message);
                session.writer.flush();
            } catch (Exception e) {
                // 客户端断开导致发送失败：记录日志并移除，广播继续
                ServerLogger.warn("广播消息失败，移除客户端 clientId=" + clientId + " 异常：" + e.getMessage());
                clients.remove(clientId);
            }
        }
    }
}
