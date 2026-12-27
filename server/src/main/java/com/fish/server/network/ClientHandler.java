package com.fish.server.network;

import com.fish.common.constant.SystemConstants;
import com.fish.common.model.Fish;
import com.fish.common.model.QueryCondition;
import com.fish.common.protocol.MessageType;
import com.fish.common.protocol.Request;
import com.fish.common.protocol.Response;
import com.fish.server.config.ServerConfig;
import com.fish.server.service.FileService;
import com.fish.server.service.FishService;
import com.fish.server.util.ServerLogger;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.reflect.Type;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 客户端连接处理器，每个客户端连接对应一个线程。
 * 支持 CONNECT 握手、QUERY/REFRESH 查询以及 ADD、UPDATE、DELETE 增删改，
 * 支持 OPEN、SAVE、SAVE_AS、BACKUP、RESTORE、EXPORT 文件操作：
 * 读取一行 JSON -> 解析 Request -> 按 type 分发 -> 返回响应。
 */
public class ClientHandler implements Runnable {

    /** serializeNulls：保证失败响应中 data 字段输出为 null，与协议文档一致 */
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private final Socket socket;
    private final FishService fishService;
    private final FileService fileService;

    /** 本连接 CONNECT 成功后分配的 clientId，未连接时为 null */
    private String clientId;

    public ClientHandler(Socket socket, FishService fishService, FileService fileService) {
        this.socket = socket;
        this.fishService = fishService;
        this.fileService = fileService;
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

                if (request == null || request.getType() == null) {
                    ServerLogger.warn("请求缺少消息类型 address=" + address);
                    send(writer, new Response<>(ServerConfig.BAD_REQUEST, "请求格式错误", null));
                    continue;
                }

                try {
                    switch (request.getType()) {
                        case CONNECT -> handleConnect(request, writer, address);
                        case QUERY -> handleQuery(request, writer, address);
                        case ADD -> handleAdd(request, writer, address);
                        case UPDATE -> handleUpdate(request, writer, address);
                        case DELETE -> handleDelete(request, writer, address);
                        case OPEN -> handleOpen(request, writer, address);
                        case SAVE -> handleSave(request, writer, address);
                        case SAVE_AS -> handleSaveAs(request, writer, address);
                        case BACKUP -> handleBackup(request, writer, address);
                        case RESTORE -> handleRestore(request, writer, address);
                        case EXPORT -> handleExport(request, writer, address);
                        case REFRESH -> handleRefresh(request, writer, address);
                        default -> {
                            ServerLogger.warn("收到不支持的消息类型 address=" + address + " type=" + request.getType());
                            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "不支持的消息类型：" + request.getType(), null));
                        }
                    }
                } catch (Exception e) {
                    // 单个请求出错不能导致服务器崩溃：记录日志、返回 500、继续服务
                    ServerLogger.error("处理请求异常 address=" + address + " type=" + request.getType(), e);
                    send(writer, new Response<>(SystemConstants.ERROR, "服务器内部错误", null));
                }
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
     * 处理 CONNECT 握手：校验 nickname -> 生成 clientId -> 注册在线客户端 -> 返回连接信息。
     */
    private void handleConnect(Request request, PrintWriter writer, String address) {
        // 已连接成功的客户端不允许重复 CONNECT
        if (clientId != null) {
            ServerLogger.warn("重复 CONNECT 请求 clientId=" + clientId + " address=" + address);
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "已连接，无需重复 CONNECT", null));
            return;
        }

        // 读取 nickname 并校验：不能为空或只包含空白字符
        String nickname = readNickname(request);
        if (nickname == null) {
            ServerLogger.warn("客户端昵称为空 address=" + address);
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "昵称不能为空", null));
            return;
        }

        // nickname 有效：生成 clientId 并注册在线客户端
        clientId = ClientSessionManager.getInstance().register(writer);
        ServerLogger.info("客户端连接成功 clientId=" + clientId + " address=" + address);

        ConnectData data = new ConnectData(ServerConfig.SERVER_NAME, ServerConfig.SERVER_VERSION, clientId);
        send(writer, new Response<>(SystemConstants.SUCCESS, "连接成功", data));
    }

    /**
     * 处理 QUERY 查询：解析查询条件 -> 调用 FishService -> 返回 Response<List<Fish>>。
     */
    private void handleQuery(Request request, PrintWriter writer, String address) {
        // 解析 keyword、family、habitat、sortField、sortOrder
        QueryCondition condition = parseQueryCondition(request.getData());

        List<Fish> result;
        try {
            result = fishService.query(condition);
        } catch (IllegalArgumentException e) {
            // 查询参数错误，返回 400，不向客户端发送堆栈
            ServerLogger.warn("查询参数错误 address=" + address + " 异常：" + e.getMessage());
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "查询参数错误", null));
            return;
        } catch (Exception e) {
            // 查询服务器内部异常只写日志，不向客户端发送堆栈
            ServerLogger.error("查询服务器异常 address=" + address, e);
            send(writer, new Response<>(SystemConstants.ERROR, "查询失败", null));
            return;
        }

        if (result.isEmpty()) {
            ServerLogger.info("查询无结果 address=" + address);
            send(writer, new Response<>(SystemConstants.SUCCESS, "没有符合条件的记录", result));
        } else {
            ServerLogger.info("查询成功 address=" + address + " 返回 " + result.size() + " 条");
            send(writer, new Response<>(SystemConstants.SUCCESS, "查询成功", result));
        }
    }

    /**
     * 处理 ADD 新增：解析 data.fish -> 调用 addFish -> 返回统一响应。
     */
    private void handleAdd(Request request, PrintWriter writer, String address) {
        Fish fish;
        try {
            fish = parseFish(request.getData());
        } catch (Exception e) {
            ServerLogger.warn("新增请求鱼类资料解析失败 address=" + address + " 异常：" + e.getMessage());
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "鱼类资料格式错误", null));
            return;
        }
        send(writer, fishService.addFish(fish, clientId));
    }

    /**
     * 处理 UPDATE 修改：解析 data.fish -> 调用 updateFish -> 返回统一响应。
     */
    private void handleUpdate(Request request, PrintWriter writer, String address) {
        Fish fish;
        try {
            fish = parseFish(request.getData());
        } catch (Exception e) {
            ServerLogger.warn("修改请求鱼类资料解析失败 address=" + address + " 异常：" + e.getMessage());
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "鱼类资料格式错误", null));
            return;
        }
        send(writer, fishService.updateFish(fish, clientId));
    }

    /**
     * 处理 DELETE 删除：解析 data.id -> 调用 deleteFish -> 返回统一响应。
     */
    private void handleDelete(Request request, PrintWriter writer, String address) {
        String id = getString(request.getData(), "id");
        send(writer, fishService.deleteFish(id, clientId));
    }

    /**
     * 处理 OPEN 打开：解析 data.fileName -> 调用 FileService.open -> 返回统一响应。
     * 文件名和文件内容都由 FileService 校验，读取失败时服务器工作数据保持不变。
     */
    private void handleOpen(Request request, PrintWriter writer, String address) {
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.open(fileName, clientId));
    }

    /**
     * 处理 SAVE 保存：解析 data.fileName -> 调用 FileService.save -> 返回统一响应。
     */
    private void handleSave(Request request, PrintWriter writer, String address) {
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.save(fileName, clientId));
    }

    /**
     * 处理 SAVE_AS 另存为：解析 data.fileName -> 调用 FileService.saveAs -> 返回统一响应。
     */
    private void handleSaveAs(Request request, PrintWriter writer, String address) {
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.saveAs(fileName, clientId));
    }

    /**
     * 处理 BACKUP 备份：无参数，直接调用 FileService.backup -> 返回统一响应。
     */
    private void handleBackup(Request request, PrintWriter writer, String address) {
        send(writer, fileService.backup(clientId));
    }

    /**
     * 处理 RESTORE 恢复：解析 data.fileName -> 调用 FileService.restore -> 返回统一响应。
     * 备份文件校验失败时服务器工作数据保持不变。
     */
    private void handleRestore(Request request, PrintWriter writer, String address) {
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.restore(fileName, clientId));
    }

    /**
     * 处理 EXPORT 导出：解析 data.scope、data.fileName、data.fishList -> 调用 FileService.export。
     * fishList 只对 CURRENT_RESULT 有意义，由客户端提供当前查询结果。
     */
    private void handleExport(Request request, PrintWriter writer, String address) {
        String scope = getString(request.getData(), "scope");
        String fileName = getString(request.getData(), "fileName");
        List<Fish> fishList;
        try {
            fishList = parseFishList(request.getData());
        } catch (Exception e) {
            ServerLogger.warn("导出请求鱼类列表解析失败 address=" + address + " 异常：" + e.getMessage());
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "导出数据格式错误", null));
            return;
        }
        send(writer, fileService.export(scope, fileName, fishList, clientId));
    }

    /**
     * 处理 REFRESH 刷新：返回服务器当前全部数据，供其他客户端获取最新数据。
     */
    private void handleRefresh(Request request, PrintWriter writer, String address) {
        List<Fish> fishes = fishService.findAll();
        ServerLogger.info("刷新成功 address=" + address + " 返回 " + fishes.size() + " 条");
        send(writer, new Response<>(SystemConstants.SUCCESS, "刷新成功", fishes));
    }

    /**
     * 从请求 data 中解析 fish 字段。
     * fish 缺失时返回 null；字段格式非法（例如体长不是数字）时抛出异常。
     */
    private Fish parseFish(Map<String, Object> data) {
        if (data == null || data.get("fish") == null) {
            return null;
        }
        return GSON.fromJson(GSON.toJson(data.get("fish")), Fish.class);
    }

    /**
     * 从请求 data 中解析 fishList 字段。
     * fishList 缺失时返回 null；字段格式非法时抛出异常。
     */
    private List<Fish> parseFishList(Map<String, Object> data) {
        if (data == null || data.get("fishList") == null) {
            return null;
        }
        Type listType = new TypeToken<List<Fish>>() {}.getType();
        return GSON.fromJson(GSON.toJson(data.get("fishList")), listType);
    }

    /**
     * 从请求 data 中解析查询条件，缺失的字段按空字符串处理（表示不限制）。
     */
    private QueryCondition parseQueryCondition(Map<String, Object> data) {
        QueryCondition condition = new QueryCondition();
        if (data != null) {
            condition.setKeyword(getString(data, "keyword"));
            condition.setFamily(getString(data, "family"));
            condition.setHabitat(getString(data, "habitat"));
            condition.setSortField(getString(data, "sortField"));
            condition.setSortOrder(getString(data, "sortOrder"));
        }
        return condition;
    }

    /**
     * 从 data 中读取字符串字段，缺失或为 null 时返回空字符串。
     */
    private String getString(Map<String, Object> data, String key) {
        Object value = data.get(key);
        return value == null ? "" : String.valueOf(value).trim();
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
