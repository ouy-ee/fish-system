package com.fish.server.util;

import com.fish.server.auth.SessionManager;
import com.fish.server.config.ServerConfig;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 操作记录服务。
 * 将重要操作（连接断开、登录退出、增删改、文件操作、批注、聊天、越权、异常）以结构化格式
 * 写入 logs/operation.log，username 和 role 根据 clientId 从登录会话中自动解析。
 *
 * 格式：时间 级别 clientId=C001 username=student role=USER action=UPDATE target=F0001 result=SUCCESS note=-
 * 每条日志包含：时间、级别、clientId、username、角色、操作、目标、结果、说明。
 *
 * 安全约定：不记录明文密码和 passwordHash，不记录完整敏感 sessionId（会话编号只记录在内存中）。
 */
public class OperationLogService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String LOG_FILE = ServerConfig.LOG_DIR + "/operation.log";

    private OperationLogService() {
    }

    /**
     * 记录一条操作。username 和角色根据 clientId 从登录会话自动解析，未登录时为 "-"。
     * result 为 SUCCESS 时按 INFO 记录，其他结果按 WARN 记录。
     *
     * @param clientId 操作人 clientId，可以为 null
     * @param action   操作类型，例如 CONNECT、ADD、UPDATE、SAVE、CHAT、ANNOTATION、VIEW_LOGS
     * @param target   操作目标（鱼类 id 或文件名等），可以为 null
     * @param result   操作结果，例如 SUCCESS、FAILED
     */
    public static void log(String clientId, String action, String target, String result) {
        SessionManager sessionManager = SessionManager.getInstance();
        write(clientId, sessionManager.getUsername(clientId), sessionManager.getRole(clientId),
                action, target, result, null);
    }

    /**
     * 记录登录、退出等认证相关日志，调用方直接提供用户名和角色。
     * 登录失败时用户名以外的信息未知，username 传尝试登录的用户名、role 传 null。
     */
    public static void logAuth(String clientId, String username, String role, String action, String result) {
        write(clientId, username, role, action, null, result, null);
    }

    /**
     * 记录越权访问：action 为被拒绝的操作，result 固定为 DENIED。
     *
     * @param note 说明，例如“当前角色没有执行该操作的权限”或“未登录或会话已失效”
     */
    public static void logDenied(String clientId, String username, String role, String deniedAction, String note) {
        write(clientId, username, role, deniedAction, null, "DENIED", note);
    }

    /**
     * 组装并写入一条日志行。
     */
    private static void write(String clientId, String username, String role,
                              String action, String target, String result, String note) {
        String level = "SUCCESS".equals(result) ? "INFO" : "WARN";
        String line = TIME_FORMAT.format(LocalDateTime.now())
                + " " + level
                + " clientId=" + safe(clientId)
                + " username=" + safe(username)
                + " role=" + safe(role)
                + " action=" + safe(action)
                + " target=" + safe(target)
                + " result=" + safe(result)
                + " note=" + safe(note);
        write(line);
    }

    private static String safe(String value) {
        return value == null || value.trim().isEmpty() ? "-" : value.trim();
    }

    /**
     * 追加写入操作日志文件。同步执行，保证多线程下日志行完整不交错。
     */
    private static synchronized void write(String line) {
        File dir = new File(ServerConfig.LOG_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(LOG_FILE, StandardCharsets.UTF_8, true))) {
            writer.write(line);
            writer.newLine();
        } catch (IOException e) {
            System.err.println("操作日志写入失败：" + e.getMessage());
        }
    }
}
