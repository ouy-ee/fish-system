package com.fish.server.config;

public class ServerConfig {
    /** 服务器监听地址，0.0.0.0 表示监听所有网卡，允许局域网其他设备连接 */
    public static final String BIND_HOST = "0.0.0.0";
    public static final int DEFAULT_PORT = 8888;
    public static final String DATA_DIR = "data";
    public static final String DATA_FILE = "data/fish_real.txt";
    /** 用户文件，服务器独占管理，客户端不能直接读取 */
    public static final String USERS_FILE = "data/users.json";
    public static final String BACKUP_DIR = "data/backup";
    public static final String EXPORT_DIR = "data/export";
    public static final String IMAGE_DIR = "images";
    public static final String LOG_DIR = "logs";
    public static final String SERVER_NAME = "Fish Information Server";
    public static final String SERVER_VERSION = "1.0";

    /** 会话有效期（小时），超过后需要重新登录 */
    public static final int SESSION_TIMEOUT_HOURS = 2;

    /** 参数错误状态码，例如昵称为空 */
    public static final int BAD_REQUEST = 400;
    /** 未登录或身份失效状态码，例如未携带 sessionId 或会话已过期 */
    public static final int UNAUTHORIZED = 401;
    /** 无权限状态码，例如 USER 执行管理操作或禁用账号登录 */
    public static final int FORBIDDEN = 403;
    /** 资料不存在状态码，例如修改或删除不存在的鱼类 id */
    public static final int NOT_FOUND = 404;
    /** 数据冲突状态码，例如新增时鱼类 id 重复 */
    public static final int CONFLICT = 409;
}
