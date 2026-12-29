package com.fish.server.service;

import com.fish.server.auth.SessionManager;
import com.fish.server.network.ClientSessionManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 服务器工作数据版本跟踪。
 * 服务器只维护一份当前工作数据，ADD、UPDATE、DELETE、OPEN、RESTORE 成功后
 * dataVersion 加 1 并记录最后修改人和修改时间；
 * REFRESH 返回版本信息，客户端据此判断服务器数据是否更新并重新获取最新数据。
 * 所有方法同步执行，保证并发修改下版本信息一致。
 */
public class DataVersionService {

    private static final DataVersionService INSTANCE = new DataVersionService();

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 当前数据版本，服务器启动加载初始数据时为 1，每次数据变化加 1 */
    private long dataVersion = 1;

    /** 最后修改人昵称，尚无修改时为 "-" */
    private String lastModifiedBy = "-";

    /** 最后修改时间，尚无修改时为 "-" */
    private String lastModifiedAt = "-";

    private DataVersionService() {
    }

    public static DataVersionService getInstance() {
        return INSTANCE;
    }

    /**
     * 记录一次数据变化：dataVersion 加 1，更新最后修改人和时间。
     * 修改人按 operator（clientId）解析昵称，未登录时回退到用户名。
     */
    public synchronized void recordChange(String operator) {
        dataVersion++;
        lastModifiedBy = resolveModifier(operator);
        lastModifiedAt = TIME_FORMAT.format(LocalDateTime.now());
    }

    /**
     * 按 clientId 解析修改人昵称：优先使用连接上绑定登录会话后的昵称，
     * 回退到登录用户名，都拿不到时使用 "-"。
     */
    private String resolveModifier(String clientId) {
        String nickname = ClientSessionManager.getInstance().getNickname(clientId);
        if (nickname != null && !nickname.trim().isEmpty()) {
            return nickname.trim();
        }
        String username = SessionManager.getInstance().getUsername(clientId);
        return username == null || username.trim().isEmpty() ? "-" : username.trim();
    }

    public synchronized long getDataVersion() {
        return dataVersion;
    }

    public synchronized String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public synchronized String getLastModifiedAt() {
        return lastModifiedAt;
    }
}
