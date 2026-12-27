package com.fish.server.util;

import com.fish.server.config.ServerConfig;
import com.fish.server.network.ClientSessionManager;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 操作记录服务。
 * 将重要操作（连接断开、增删改、文件操作、批注、聊天、异常）以结构化格式
 * 写入 logs/operation.log，昵称根据 clientId 从在线会话中自动解析。
 *
 * 格式：时间 级别 clientId=C001 nickname=学生A action=UPDATE fishId=F0001 result=SUCCESS
 */
public class OperationLogService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String LOG_FILE = ServerConfig.LOG_DIR + "/operation.log";

    private OperationLogService() {
    }

    /**
     * 记录一条操作。result 为 SUCCESS 时按 INFO 记录，其他结果按 WARN 记录。
     *
     * @param clientId 操作人 clientId，可以为 null
     * @param action   操作类型，例如 CONNECT、ADD、UPDATE、SAVE、CHAT、ANNOTATION
     * @param fishId   操作目标 id（鱼类 id 或文件名），可以为 null
     * @param result   操作结果，例如 SUCCESS、FAILED
     */
    public static void log(String clientId, String action, String fishId, String result) {
        String nickname = ClientSessionManager.getInstance().getNickname(clientId);
        String level = "SUCCESS".equals(result) ? "INFO" : "WARN";
        String line = TIME_FORMAT.format(LocalDateTime.now())
                + " " + level
                + " clientId=" + safe(clientId)
                + " nickname=" + safe(nickname)
                + " action=" + safe(action)
                + " fishId=" + safe(fishId)
                + " result=" + safe(result);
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
