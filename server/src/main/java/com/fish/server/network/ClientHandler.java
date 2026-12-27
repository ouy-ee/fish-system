package com.fish.server.network;

import com.fish.common.constant.SystemConstants;
import com.fish.common.protocol.MessageType;
import com.fish.common.protocol.Request;
import com.fish.common.protocol.Response;
import com.fish.server.config.ServerConfig;
import com.fish.server.util.ServerLogger;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * 客户端连接处理器，每个客户端连接对应一个线程。
 * 当前阶段只处理 CONNECT 握手：
 * 读取一行 JSON -> 解析 Request -> 校验 nickname -> 生成 clientId -> 返回响应。
 */
public class ClientHandler implements Runnable {

    /** serializeNulls：保证失败响应中 data 字段输出为 null，与协议文档一致 */
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private final Socket socket;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    /**
     * CONNECT 成功响应中的连接信息。
     * 字段顺序与协议文档保持一致：serverName、serverVersion、clientId。
     */
    private static class ConnectData {
        private final String serverName;
        private final String serverVersion;
        private final String clientId;

        ConnectData(String serverName, String serverVersion, String clientId) {
            this.serverName = serverName;
            this.serverVersion = serverVersion;
            this.clientId = clientId;
        }
    }

    @Override
    public void run() {
        String address = socket.getRemoteSocketAddress() == null
                ? "unknown" : socket.getRemoteSocketAddress().toString();
        String clientId = null;

        try (socket;
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter writer = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true)) {

            ServerLogger.info("客户端连接 address=" + address);

            // 循环读取客户端发送的每行 JSON
            String line;
            while ((line = reader.readLine()) != null) {
                Request request;
                try {
                    request = GSON.fromJson(line, Request.class);
                } catch (Exception e) {
                    // 请求不是合法 JSON，属于客户端参数/格式错误，返回 400，不向客户端发送堆栈
                    ServerLogger.warn("请求 JSON 解析失败 address=" + address + " 异常：" + e.getMessage());
                    send(writer, new Response<>(ServerConfig.BAD_REQUEST, "请求格式错误", null));
                    continue;
                }

                if (request == null || request.getType() != MessageType.CONNECT) {
                    ServerLogger.warn("收到不支持的消息类型 address=" + address
                            + " type=" + (request == null ? "null" : request.getType()));
                    send(writer, new Response<>(ServerConfig.BAD_REQUEST, "当前阶段仅支持 CONNECT", null));
                    continue;
                }

                // 已连接成功的客户端不允许重复 CONNECT
                if (clientId != null) {
                    ServerLogger.warn("重复 CONNECT 请求 clientId=" + clientId + " address=" + address);
                    send(writer, new Response<>(ServerConfig.BAD_REQUEST, "已连接，无需重复 CONNECT", null));
                    continue;
                }

                // 读取 nickname 并校验：不能为空或只包含空白字符
                String nickname = readNickname(request);
                if (nickname == null) {
                    ServerLogger.warn("客户端昵称为空 address=" + address);
                    send(writer, new Response<>(ServerConfig.BAD_REQUEST, "昵称不能为空", null));
                    continue;
                }

                // nickname 有效：生成 clientId 并注册在线客户端
                clientId = ClientSessionManager.getInstance().register(writer);
                ServerLogger.info("客户端连接成功 clientId=" + clientId + " address=" + address);

                ConnectData data = new ConnectData(ServerConfig.SERVER_NAME, ServerConfig.SERVER_VERSION, clientId);
                send(writer, new Response<>(SystemConstants.SUCCESS, "连接成功", data));
            }

            // readLine 返回 null：客户端正常关闭连接
            ServerLogger.info("客户端断开 clientId=" + clientId + " address=" + address);
        } catch (IOException e) {
            // 客户端异常断开连接
            ServerLogger.info("客户端断开 clientId=" + clientId + " address=" + address + " 异常：" + e.getMessage());
        } catch (Exception e) {
            // 服务器内部异常只写入日志，不向客户端发送 Java 堆栈
            ServerLogger.error("处理客户端消息异常 clientId=" + clientId + " address=" + address, e);
        } finally {
            // 释放连接并从在线客户端列表移除
            ClientSessionManager.getInstance().remove(clientId);
        }
    }

    /**
     * 从请求 data 中读取 nickname，去除首尾空白。
     * nickname 不存在、为 null、为空或只包含空白字符时返回 null。
     */
    private String readNickname(Request request) {
        if (request.getData() == null || request.getData().get("nickname") == null) {
            return null;
        }
        String nickname = String.valueOf(request.getData().get("nickname")).trim();
        return nickname.isEmpty() ? null : nickname;
    }

    /**
     * 向客户端发送一行 JSON 响应。
     */
    private void send(PrintWriter writer, Response<?> response) {
        writer.println(GSON.toJson(response));
    }
}