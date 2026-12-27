package com.fish.server.util;

/**
 * 文件名安全校验工具。
 * 文件操作接口只接受简单文件名，服务器负责拼接固定目录，
 * 防止客户端通过路径穿越把文件写到项目目录之外的任意位置。
 */
public class FileNameValidator {

    private FileNameValidator() {
    }

    /**
     * 校验文件名。返回错误信息，返回 null 表示校验通过。
     *
     * 规则：
     * - 不能为空或只包含空白字符
     * - 不能包含路径分隔符 / 和 \
     * - 不能包含 ..
     * - 只能包含中文、字母、数字、下划线、点、连字符
     */
    public static String validate(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return "文件名不能为空";
        }
        if (fileName.contains("/") || fileName.contains("\\")) {
            return "文件名不能包含路径分隔符";
        }
        if (fileName.contains("..")) {
            return "文件名不能包含 ..";
        }
        if (!fileName.matches("[A-Za-z0-9._\\-\\u4e00-\\u9fa5]+")) {
            return "文件名包含非法字符";
        }
        return null;
    }
}
