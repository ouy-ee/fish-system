package com.fish.server.repository;

import java.io.IOException;

/**
 * 数据文件格式或内容校验异常。
 * 例如字段数量不是八个、id 为空、id 重复、体长不是合法数字。
 * 与普通 IO 异常区分：格式异常返回 400 给客户端，IO 异常返回 500。
 */
public class FileFormatException extends IOException {

    public FileFormatException(String message) {
        super(message);
    }

    public FileFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
