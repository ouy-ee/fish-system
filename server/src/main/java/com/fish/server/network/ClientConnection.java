package com.fish.server.network;

import java.io.PrintWriter;
import java.net.Socket;

/**
 * 客户端连接对象。
 * CONNECT 成功后由 ClientSessionManager 注册并分配 clientId；
 * LOGIN 成功后绑定登录会话（sessionId、username、nickname、role），
 * 聊天时服务器以绑定后的身份为准，避免客户端伪造其他账号发送消息。
 * 会话身份字段用 volatile 保证广播线程和其他线程读取时可见。
 */
public class ClientConnection {

    /** CONNECT 成功后由 ClientSessionManager 分配的连接编号，例如 C001 */
    private volatile String clientId;

    /** 登录成功后绑定的会话编号，未登录时为 null */
    private volatile String sessionId;

    /** 登录用户名，未登录时为 null */
    private volatile String username;

    /** 昵称：CONNECT 时登记的昵称，登录成功后替换为登录用户的昵称 */
    private volatile String nickname;

    /** 登录用户角色，未登录时为 null */
    private volatile String role;

    /** 连接输出流，向该客户端发送消息时以它作为同步锁保证消息不交叉 */
    private final PrintWriter writer;

    /** 客户端 Socket */
    private final Socket socket;

    public ClientConnection(PrintWriter writer, Socket socket) {
        this.writer = writer;
        this.socket = socket;
    }

    /**
     * 登录成功后绑定会话身份：sessionId、username、nickname、role。
     * 之后聊天和批注以会话中的身份为准。
     */
    public void bindSession(String sessionId, String username, String nickname, String role) {
        this.sessionId = sessionId;
        this.username = username;
        this.nickname = nickname;
        this.role = role;
    }

    /**
     * 退出登录或会话销毁后清除会话身份，回到未登录状态。
     */
    public void clearSession() {
        this.sessionId = null;
        this.username = null;
        this.role = null;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public String getUsername() {
        return username;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getRole() {
        return role;
    }

    public PrintWriter getWriter() {
        return writer;
    }

    public Socket getSocket() {
        return socket;
    }
}
