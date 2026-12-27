package com.fish.server.config;

public class ServerConfig {
    public static final int DEFAULT_PORT = 8888;
    public static final String DATA_DIR = "data";
    public static final String DATA_FILE = "data/fish_real.txt";
    public static final String BACKUP_DIR = "data/backup";
    public static final String EXPORT_DIR = "data/export";
    public static final String IMAGE_DIR = "images";
    public static final String LOG_DIR = "logs";
    public static final String SERVER_NAME = "Fish Information Server";
    public static final String SERVER_VERSION = "1.0";

    /** 参数错误状态码，例如昵称为空 */
    public static final int BAD_REQUEST = 400;
    /** 资料不存在状态码，例如修改或删除不存在的鱼类 id */
    public static final int NOT_FOUND = 404;
    /** 数据冲突状态码，例如新增时鱼类 id 重复 */
    public static final int CONFLICT = 409;
}
