package com.fish.server.util;

import com.fish.server.config.ServerConfig;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 服务器日志工具。
 * 负责创建 logs 目录，并将日志同时输出到控制台和 logs/server.log。
 * 日志格式：时间 级别 事件内容
 */
public class ServerLogger {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String LOG_FILE = ServerConfig.LOG_DIR + "/server.log";

    private ServerLogger() {
    }

    /**
     * 初始化日志系统：创建 logs 目录。
     */
    public static void init() {
        File dir = new File(ServerConfig.LOG_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            System.err.println("日志目录创建失败：" + dir.getAbsolutePath());
        }
        // 强制控制台输出使用 UTF-8，避免 Windows 控制台中文乱码
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8));
    }

    public static void info(String message) {
        log("INFO", message);
    }

    public static void warn(String message) {
        log("WARN", message);
    }

    public static void error(String message) {
        log("ERROR", message);
    }

    public static void error(String message, Throwable t) {
        log("ERROR", message + " 异常：" + throwableToString(t));
    }

    /**
     * 写入一条日志。同步执行，保证多线程下日志行完整不交错。
     */
    private static synchronized void log(String level, String message) {
        String line = TIME_FORMAT.format(LocalDateTime.now()) + " " + level + " " + message;

        // 输出到控制台
        System.out.println(line);

        // 追加写入日志文件，目录不存在时先创建
        File dir = new File(ServerConfig.LOG_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(LOG_FILE, StandardCharsets.UTF_8, true))) {
            writer.write(line);
            writer.newLine();
        } catch (IOException e) {
            System.err.println("日志文件写入失败：" + e.getMessage());
        }
    }

    private static String throwableToString(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }
}
