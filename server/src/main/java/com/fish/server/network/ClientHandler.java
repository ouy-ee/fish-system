package com.fish.server.network;

import com.fish.common.constant.SystemConstants;
import com.fish.common.model.Fish;
import com.fish.common.model.QueryCondition;
import com.fish.common.protocol.MessageType;
import com.fish.common.protocol.Request;
import com.fish.common.protocol.Response;
import com.fish.server.auth.AuthService;
import com.fish.server.auth.PermissionService;
import com.fish.server.auth.SessionManager;
import com.fish.server.config.ServerConfig;
import com.fish.server.log.LogQueryService;
import com.fish.server.model.Session;
import com.fish.server.service.AnnotationService;
import com.fish.server.service.ChatService;
import com.fish.server.service.DataVersionService;
import com.fish.server.service.FileService;
import com.fish.server.service.FishService;
import com.fish.server.util.ImagePathUtil;
import com.fish.server.util.OperationLogService;
import com.fish.server.util.ServerLogger;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.reflect.Type;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * 客户端连接处理器，每个客户端连接对应一个线程。
 * 支持 CONNECT 握手、LOGIN 登录、LOGOUT 退出和 VIEW_LOGS 日志查询，
 * 支持 QUERY/REFRESH 查询以及 ADD、UPDATE、DELETE 增删改，
 * 支持 OPEN、SAVE、SAVE_AS、BACKUP、RESTORE、EXPORT 文件操作，
 * 支持 GET_DETAIL 详情、CHAT 聊天广播和 ANNOTATION 批注：
 * 读取一行 JSON -> 解析 Request -> 按 type 分发 -> 返回响应。
 * 聊天广播由服务器主动推送给所有在线客户端，本线程只负责读取该连接的输入流。
 *
 * 权限校验：ADD、UPDATE、DELETE、OPEN、SAVE、SAVE_AS、BACKUP、RESTORE、EXPORT、
 * VIEW_LOGS 必须携带有效 sessionId 且角色拥有对应权限，
 * 校验流程：读取 sessionId -> 检查会话是否存在 -> 检查会话是否有效 ->
 * 获取当前角色 -> 判断是否拥有当前权限 -> 有权限则执行，无权限返回 403。
 * 权限由服务器判断，客户端隐藏按钮不能代替服务器端权限校验。
 */
public class ClientHandler implements Runnable {

    /** serializeNulls：保证失败响应中 data 字段输出为 null，与协议文档一致 */
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private final Socket socket;
    private final FishService fishService;
    private final FileService fileService;
    private final ChatService chatService;
    private final AnnotationService annotationService;
    private final AuthService authService;
    private final LogQueryService logQueryService;

    /** 本连接 CONNECT 成功后分配的 clientId，未连接时为 null */
    private String clientId;

    /** 本连接 CONNECT 时登记的昵称，聊天和批注以服务器登记的为准 */
    private String nickname;

    public ClientHandler(Socket socket, FishService fishService, FileService fileService,
                         ChatService chatService, AnnotationService annotationService,
                         AuthService authService, LogQueryService logQueryService) {
        this.socket = socket;
        this.fishService = fishService;
        this.fileService = fileService;
        this.chatService = chatService;
        this.annotationService = annotationService;
        this.authService = authService;
        this.logQueryService = logQueryService;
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
                        case LOGIN -> handleLogin(request, writer, address);
                        case LOGOUT -> handleLogout(request, writer, address);
                        case QUERY -> handleQuery(request, writer, address);
                        case GET_DETAIL -> handleGetDetail(request, writer, address);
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
                        case CHAT -> handleChat(request, writer, address);
                        case ANNOTATION -> handleAnnotation(request, writer, address);
                        case VIEW_LOGS -> handleViewLogs(request, writer, address);
                        default -> {
                            ServerLogger.warn("收到不支持的消息类型 address=" + address + " type=" + request.getType());
                            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "不支持的消息类型：" + request.getType(), null));
                        }
                    }
                } catch (Exception e) {
                    // 单个请求出错不能导致服务器崩溃：记录日志、返回 500、继续服务
                    ServerLogger.error("处理请求异常 address=" + address + " type=" + request.getType(), e);
                    OperationLogService.log(clientId, "ERROR", null, "FAILED");
                    send(writer, new Response<>(SystemConstants.ERROR, "服务器内部错误", null));
                }
            }

            // readLine 返回 null：客户端正常关闭连接
            ServerLogger.info("客户端断开 clientId=" + clientId + " address=" + address);
            OperationLogService.log(clientId, "DISCONNECT", null, "SUCCESS");
        } catch (IOException e) {
            // 客户端异常断开连接
            ServerLogger.info("客户端断开 clientId=" + clientId + " address=" + address + " 异常：" + e.getMessage());
            OperationLogService.log(clientId, "DISCONNECT", null, "FAILED");
        } catch (Exception e) {
            // 服务器内部异常只写入日志，不向客户端发送 Java 堆栈
            ServerLogger.error("处理客户端消息异常 clientId=" + clientId + " address=" + address, e);
            OperationLogService.log(clientId, "ERROR", null, "FAILED");
        } finally {
            // 释放连接并从在线客户端列表移除，同时销毁该连接的登录会话
            ClientSessionManager.getInstance().remove(clientId);
            SessionManager.getInstance().destroyByClientId(clientId);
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

        // nickname 有效：创建连接对象并注册在线客户端，clientId 由 ClientSessionManager 分配
        this.nickname = nickname;
        ClientConnection connection = new ClientConnection(writer, socket);
        connection.setNickname(nickname);
        clientId = ClientSessionManager.getInstance().register(connection);
        ServerLogger.info("客户端连接成功 clientId=" + clientId + " nickname=" + nickname + " address=" + address);
        OperationLogService.log(clientId, "CONNECT", null, "SUCCESS");

        ConnectData data = new ConnectData(ServerConfig.SERVER_NAME, ServerConfig.SERVER_VERSION, clientId);
        send(writer, new Response<>(SystemConstants.SUCCESS, "连接成功", data));
    }

    /**
     * 处理 LOGIN 登录：解析 username、password -> AuthService 校验并创建会话。
     * 密码只传给 AuthService 做哈希比对，不写入任何日志。
     * 登录成功返回 sessionId、clientId、username、nickname、role 和 permissions，
     * 同时把会话身份（clientId、sessionId、username、nickname、role）绑定到客户端连接，
     * 之后聊天以会话中的身份为准。
     */
    private void handleLogin(Request request, PrintWriter writer, String address) {
        String username = getString(request.getData(), "username");
        String password = request.getData() == null || request.getData().get("password") == null
                ? null : String.valueOf(request.getData().get("password"));
        Response<?> response = authService.login(username, password, clientId);
        if (response.getCode() == SystemConstants.SUCCESS) {
            // 登录成功：把会话身份绑定到客户端连接，聊天时服务器使用会话中的 username 和 nickname
            Session session = SessionManager.getInstance().getSessionByClientId(clientId);
            if (session != null) {
                ClientSessionManager.getInstance().bindLogin(clientId, session);
            }
        }
        send(writer, response);
    }

    /**
     * 处理 LOGOUT 退出登录：销毁会话并解除连接上的会话绑定，
     * 退出后原 sessionId 不能继续调用需要权限的接口，也不能再用于聊天。
     */
    private void handleLogout(Request request, PrintWriter writer, String address) {
        String sessionId = getString(request.getData(), "sessionId");
        if (sessionId.isEmpty()) {
            ServerLogger.warn("退出登录 sessionId 为空 address=" + address);
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "sessionId 不能为空", null));
            return;
        }
        Response<?> response = authService.logout(sessionId);
        if (response.getCode() == SystemConstants.SUCCESS) {
            ClientSessionManager.getInstance().unbindSession(sessionId);
        }
        send(writer, response);
    }

    /**
     * 处理 VIEW_LOGS 日志查询：校验 ADMIN 权限 -> 解析 date、keyword、page、pageSize
     * -> LogQueryService 按日期和关键词分页查询。
     * 只有 ADMIN 可以调用，USER 调用时返回 403。
     */
    private void handleViewLogs(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_VIEW_LOGS) == null) {
            return;
        }

        String date = getString(request.getData(), "date");
        if (!date.isEmpty()) {
            try {
                LocalDate.parse(date);
            } catch (DateTimeParseException e) {
                ServerLogger.warn("日志查询日期格式错误 address=" + address + " date=" + date);
                send(writer, new Response<>(ServerConfig.BAD_REQUEST, "日期格式必须为 yyyy-MM-dd", null));
                return;
            }
        }
        String keyword = getString(request.getData(), "keyword");
        int page = parseInt(request.getData(), "page", 1, Integer.MAX_VALUE);
        int pageSize = parseInt(request.getData(), "pageSize", LogQueryService.DEFAULT_PAGE_SIZE,
                LogQueryService.MAX_PAGE_SIZE);
        if (page <= 0 || pageSize <= 0) {
            ServerLogger.warn("日志查询分页参数错误 address=" + address + " page=" + page + " pageSize=" + pageSize);
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "page 和 pageSize 必须为正整数", null));
            return;
        }

        Response<?> response = logQueryService.query(date, keyword, page, pageSize);
        ServerLogger.info("日志查询成功 address=" + address + " date=" + (date.isEmpty() ? "-" : date)
                + " keyword=" + (keyword.isEmpty() ? "-" : keyword) + " page=" + page);
        OperationLogService.log(clientId, "VIEW_LOGS", date.isEmpty() ? null : date, "SUCCESS");
        send(writer, response);
    }

    /**
     * 校验管理类请求权限，流程与《第六阶段任务》第 6 节一致：
     * 读取 sessionId -> 检查会话是否存在 -> 检查会话是否有效 -> 获取当前角色
     * -> 判断是否拥有当前权限 -> 有权限则执行，无权限返回 403。
     *
     * @param permission 当前操作需要的权限，例如 PermissionService.PERM_ADD
     * @return 校验通过返回会话；未登录返回 401、无权限返回 403，此时返回 null
     */
    private Session requirePermission(Request request, PrintWriter writer, String address, String permission) {
        String sessionId = getString(request.getData(), "sessionId");
        Session session = authService.getValidSession(sessionId);
        if (session == null) {
            ServerLogger.warn("未登录或会话失效，拒绝访问 address=" + address + " permission=" + permission);
            OperationLogService.logDenied(clientId, null, null, permission, "未登录或会话已失效");
            send(writer, new Response<>(ServerConfig.UNAUTHORIZED, "未登录或会话已失效，请重新登录", null));
            return null;
        }
        if (!authService.hasPermission(session.getRole(), permission)) {
            ServerLogger.warn("无权限访问 address=" + address + " username=" + session.getUsername()
                    + " role=" + session.getRole() + " permission=" + permission);
            String logClientId = session.getClientId() != null ? session.getClientId() : clientId;
            OperationLogService.logDenied(logClientId, session.getUsername(), session.getRole(),
                    permission, "当前角色没有执行该操作的权限");
            send(writer, new Response<>(ServerConfig.FORBIDDEN, "当前角色没有执行该操作的权限", null));
            return null;
        }
        return session;
    }

    /**
     * 解析正整数参数。字段缺失时返回 defaultValue，格式非法时返回 0（由调用方按参数错误处理）。
     * 注意 Gson 把 JSON 数字解析为 Double，例如 1 会变成 1.0，因此不能直接用 Integer.parseInt。
     */
    private int parseInt(Map<String, Object> data, String key, int defaultValue, int max) {
        Object raw = data == null ? null : data.get(key);
        if (raw == null) {
            return defaultValue;
        }
        if (raw instanceof Number number) {
            return Math.min(number.intValue(), max);
        }
        String value = String.valueOf(raw).trim();
        if (value.isEmpty()) {
            return defaultValue;
        }
        try {
            return Math.min(Integer.parseInt(value), max);
        } catch (NumberFormatException e) {
            return 0;
        }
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
     * 处理 ADD 新增：校验 ADD 权限 -> 解析 data.fish -> 调用 addFish -> 返回统一响应。
     */
    private void handleAdd(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_ADD) == null) {
            return;
        }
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
     * 处理 UPDATE 修改：校验 UPDATE 权限 -> 解析 data.fish -> 调用 updateFish -> 返回统一响应。
     */
    private void handleUpdate(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_UPDATE) == null) {
            return;
        }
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
     * 处理 DELETE 删除：校验 DELETE 权限 -> 解析 data.id -> 调用 deleteFish -> 返回统一响应。
     */
    private void handleDelete(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_DELETE) == null) {
            return;
        }
        String id = getString(request.getData(), "id");
        send(writer, fishService.deleteFish(id, clientId));
    }

    /**
     * 处理 OPEN 打开：校验 OPEN 权限 -> 解析 data.fileName -> 调用 FileService.open -> 返回统一响应。
     * 文件名和文件内容都由 FileService 校验，读取失败时服务器工作数据保持不变。
     */
    private void handleOpen(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_OPEN) == null) {
            return;
        }
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.open(fileName, clientId));
    }

    /**
     * 处理 SAVE 保存：校验 SAVE 权限 -> 解析 data.fileName -> 调用 FileService.save -> 返回统一响应。
     */
    private void handleSave(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_SAVE) == null) {
            return;
        }
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.save(fileName, clientId));
    }

    /**
     * 处理 SAVE_AS 另存为：校验 SAVE_AS 权限 -> 解析 data.fileName -> 调用 FileService.saveAs -> 返回统一响应。
     */
    private void handleSaveAs(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_SAVE_AS) == null) {
            return;
        }
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.saveAs(fileName, clientId));
    }

    /**
     * 处理 BACKUP 备份：校验 BACKUP 权限 -> 调用 FileService.backup -> 返回统一响应。
     */
    private void handleBackup(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_BACKUP) == null) {
            return;
        }
        send(writer, fileService.backup(clientId));
    }

    /**
     * 处理 RESTORE 恢复：校验 RESTORE 权限 -> 解析 data.fileName -> 调用 FileService.restore -> 返回统一响应。
     * 备份文件校验失败时服务器工作数据保持不变。
     */
    private void handleRestore(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_RESTORE) == null) {
            return;
        }
        String fileName = getString(request.getData(), "fileName");
        send(writer, fileService.restore(fileName, clientId));
    }

    /**
     * 处理 EXPORT 导出：校验 EXPORT 权限 -> 解析 data.scope、data.fileName、data.fishList
     * -> 调用 FileService.export。
     * fishList 只对 CURRENT_RESULT 有意义，由客户端提供当前查询结果。
     */
    private void handleExport(Request request, PrintWriter writer, String address) {
        if (requirePermission(request, writer, address, PermissionService.PERM_EXPORT) == null) {
            return;
        }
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
     * 处理 REFRESH 刷新：返回服务器当前唯一工作数据（dataVersion、lastModifiedBy、
     * lastModifiedAt、recordCount + fishList），供其他客户端重新获取最新数据，
     * 客户端刷新时不能继续使用本地旧缓存。
     */
    private void handleRefresh(Request request, PrintWriter writer, String address) {
        List<Fish> fishes = fishService.findAll();
        DataVersionService dataVersionService = DataVersionService.getInstance();
        ServerLogger.info("刷新成功 address=" + address + " 返回 " + fishes.size() + " 条 dataVersion="
                + dataVersionService.getDataVersion());
        send(writer, new Response<>(SystemConstants.SUCCESS, "刷新成功",
                new RefreshData(dataVersionService.getDataVersion(),
                        dataVersionService.getLastModifiedBy(),
                        dataVersionService.getLastModifiedAt(),
                        fishes.size(), fishes)));
    }

    /**
     * 处理 GET_DETAIL 查看详情：解析 data.id -> 查找鱼类资料。
     * data 在鱼类八字段之外附带受控图片相对路径 imagePath（图片不存在时为 null），
     * 客户端不能传入任意图片路径。
     */
    private void handleGetDetail(Request request, PrintWriter writer, String address) {
        String id = getString(request.getData(), "id");
        if (id.isEmpty()) {
            ServerLogger.warn("查看详情编号为空 address=" + address);
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "鱼类编号不能为空", null));
            return;
        }
        Fish fish = fishService.findById(id);
        if (fish == null) {
            ServerLogger.warn("查看详情资料不存在 address=" + address + " id=" + id);
            send(writer, new Response<>(ServerConfig.NOT_FOUND, "鱼类资料不存在", null));
            return;
        }

        // 鱼类八字段 + 受控图片路径
        JsonObject detail = GSON.toJsonTree(fish).getAsJsonObject();
        String imagePath = ImagePathUtil.getImagePath(fish.getId());
        detail.addProperty("imagePath", ImagePathUtil.exists(fish.getId()) ? imagePath : null);
        send(writer, new Response<>(SystemConstants.SUCCESS, "获取详情成功", detail));
    }

    /**
     * 处理 CHAT 聊天：解析 action、sessionId、messageId、content、sendTime
     * -> ChatService 校验并广播 CHAT_MESSAGE，本方法把 CHAT_ACK 返回给发送者。
     * 广播与确认区分：CHAT_MESSAGE 统一负责显示聊天内容，CHAT_ACK 只表示发送成功。
     * sessionId 无效返回 401，内容为空返回 400，服务器异常由外层统一返回 500，
     * 任何错误都不向客户端发送 Java 堆栈。
     */
    private void handleChat(Request request, PrintWriter writer, String address) {
        String action = getString(request.getData(), "action");
        if (action.isEmpty() || !"SEND".equalsIgnoreCase(action)) {
            ServerLogger.warn("聊天操作类型错误 address=" + address + " action=" + action);
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "聊天操作必须为 SEND", null));
            return;
        }
        String sessionId = getString(request.getData(), "sessionId");
        String messageId = getString(request.getData(), "messageId");
        String content = getString(request.getData(), "content");
        String sendTime = getString(request.getData(), "sendTime");
        send(writer, chatService.sendChatMessage(sessionId, messageId, content, sendTime));
    }

    /**
     * 处理 ANNOTATION 批注：解析 action、fishId 等参数 ->
     * action 为 ADD 时添加批注，为 LIST 时查询批注，其他值返回 400。
     */
    private void handleAnnotation(Request request, PrintWriter writer, String address) {
        String action = getString(request.getData(), "action");
        String fishId = getString(request.getData(), "fishId");

        if ("ADD".equalsIgnoreCase(action)) {
            String nickname = this.nickname != null ? this.nickname : getString(request.getData(), "nickname");
            String content = getString(request.getData(), "content");
            String createdAt = getString(request.getData(), "createdAt");
            send(writer, annotationService.addAnnotation(fishId, nickname, content, createdAt, clientId));
        } else if ("LIST".equalsIgnoreCase(action)) {
            send(writer, annotationService.listAnnotations(fishId, clientId));
        } else {
            ServerLogger.warn("批注操作类型错误 address=" + address + " action=" + action);
            send(writer, new Response<>(ServerConfig.BAD_REQUEST, "批注操作必须为 ADD 或 LIST", null));
        }
    }

    /**
     * REFRESH 响应数据：数据版本、最后修改人和时间、记录数和鱼类列表。
     * 字段顺序与协议文档保持一致：dataVersion、lastModifiedBy、lastModifiedAt、fishList。
     */
    private static class RefreshData {
        private final long dataVersion;
        private final String lastModifiedBy;
        private final String lastModifiedAt;
        private final int recordCount;
        private final List<Fish> fishList;

        RefreshData(long dataVersion, String lastModifiedBy, String lastModifiedAt,
                    int recordCount, List<Fish> fishList) {
            this.dataVersion = dataVersion;
            this.lastModifiedBy = lastModifiedBy;
            this.lastModifiedAt = lastModifiedAt;
            this.recordCount = recordCount;
            this.fishList = fishList;
        }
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
     * 从 data 中读取字符串字段，data 为 null、字段缺失或为 null 时返回空字符串。
     */
    private String getString(Map<String, Object> data, String key) {
        Object value = data == null ? null : data.get(key);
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
     * println 后显式 flush，保证成功、失败和参数错误响应都立即发送，客户端不会一直等待。
     * 以 writer 为锁，与广播线程向同一客户端发送时消息不交叉。
     */
    private void send(PrintWriter writer, Response<?> response) {
        synchronized (writer) {
            writer.println(GSON.toJson(response));
            writer.flush();
        }
    }
}
