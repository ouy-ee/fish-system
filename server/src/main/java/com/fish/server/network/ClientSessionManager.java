package com.fish.server.network;

import java.io.PrintWriter;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 在线客户端会话管理。
 * 负责生成自增 clientId、注册和移除在线客户端，
 * 为后续聊天和消息广播保留扩展能力。
 */
public class ClientSessionManager {

    private static final ClientSessionManager INSTANCE = new ClientSessionManager();

    /** 自增编号，用于生成 C001、C002... 格式的 clientId */
    private final AtomicInteger idGenerator = new AtomicInteger(0);

    /** clientId -> 客户端输出流，用于向指定客户端发送消息和广播 */
    private final ConcurrentHashMap<String, PrintWriter> clients = new ConcurrentHashMap<>();

    private ClientSessionManager() {
    }

    public static ClientSessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * 注册客户端并生成自增 clientId，例如 C001、C002、C010。
     *
     * @param writer 客户端的输出流
     * @return 新生成的 clientId
     */
    public String register(PrintWriter writer) {
        String clientId = String.format("C%03d", idGenerator.incrementAndGet());
        clients.put(clientId, writer);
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
     * 获取所有在线客户端的输出流，用于后续消息广播。
     */
    public Collection<PrintWriter> getWriters() {
        return clients.values();
    }

    /**
     * 向所有在线客户端广播一行 JSON 消息，为后续聊天功能预留。
     */
    public void broadcast(String message) {
        for (PrintWriter writer : clients.values()) {
            writer.println(message);
            writer.flush();
        }
    }
}
