package com.fish.server.log;

import com.fish.common.constant.SystemConstants;
import com.fish.common.protocol.Response;
import com.fish.server.config.ServerConfig;
import com.fish.server.util.ServerLogger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 管理员日志查询服务。
 * 读取 logs/operation.log，支持按日期（行首 yyyy-MM-dd 前缀）、关键词（包含匹配，不区分大小写）
 * 过滤并按分页返回，最新的日志排在最前。
 * 只有 ADMIN 可以调用，权限校验由 ClientHandler 完成。
 */
public class LogQueryService {

    /** 默认每页条数 */
    public static final int DEFAULT_PAGE_SIZE = 50;
    /** 每页条数上限，防止单次返回数据过大 */
    public static final int MAX_PAGE_SIZE = 200;

    private static final Path LOG_FILE = Paths.get(ServerConfig.LOG_DIR, "operation.log");

    /**
     * 按日期和关键词分页查询操作日志。
     *
     * @param date     查询日期（yyyy-MM-dd），为空表示不限制日期
     * @param keyword  关键词（不区分大小写包含匹配），为空表示不限制关键词
     * @param page     页码，从 1 开始
     * @param pageSize 每页条数，取值范围 1..MAX_PAGE_SIZE
     * @return 查询结果：total、page、pageSize、records
     */
    public Response<?> query(String date, String keyword, int page, int pageSize) {
        List<String> lines = readLogLines();

        String normalizedDate = date == null ? "" : date.trim();
        String lowerKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<String> matched = lines.stream()
                .filter(line -> normalizedDate.isEmpty() || line.startsWith(normalizedDate + " "))
                .filter(line -> lowerKeyword.isEmpty() || line.toLowerCase(Locale.ROOT).contains(lowerKeyword))
                .collect(Collectors.toList());

        int total = matched.size();
        int fromIndex = (page - 1) * pageSize;
        List<String> records = fromIndex >= total
                ? new ArrayList<>()
                : new ArrayList<>(matched.subList(fromIndex, Math.min(fromIndex + pageSize, total)));

        return new Response<>(SystemConstants.SUCCESS, "日志查询成功",
                new LogQueryData(total, page, pageSize, records));
    }

    /**
     * 读取操作日志全部行，最新的在前。文件不存在或读取失败时返回空列表并记录告警。
     */
    private List<String> readLogLines() {
        if (!Files.isRegularFile(LOG_FILE)) {
            ServerLogger.warn("操作日志文件不存在：" + LOG_FILE.toAbsolutePath());
            return Collections.emptyList();
        }
        try {
            List<String> lines = Files.readAllLines(LOG_FILE, StandardCharsets.UTF_8);
            Collections.reverse(lines);
            return lines;
        } catch (IOException e) {
            ServerLogger.error("读取操作日志失败：" + LOG_FILE.toAbsolutePath(), e);
            return Collections.emptyList();
        }
    }

    /**
     * VIEW_LOGS 响应数据。
     * 字段顺序与协议文档保持一致：total、page、pageSize、records。
     */
    private static class LogQueryData {
        private final int total;
        private final int page;
        private final int pageSize;
        private final List<String> records;

        LogQueryData(int total, int page, int pageSize, List<String> records) {
            this.total = total;
            this.page = page;
            this.pageSize = pageSize;
            this.records = records;
        }
    }
}
