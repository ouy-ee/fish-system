package com.fish.client.service;

import com.fish.client.network.SocketClient;
import com.fish.common.model.Fish;
import com.fish.common.protocol.MessageType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 客户端文件管理服务：按 docs/API.md 组装 OPEN / SAVE / SAVE_AS / BACKUP / RESTORE / EXPORT 请求。
 *
 * <p>所有文件读写由服务器完成，客户端只发送请求并展示结果，不直接读写服务器文件；
 * 请求组装和文件名校验集中在服务层，界面类不直接拼接 JSON。
 * 文件管理接口均为受权限保护接口，data 中携带当前登录会话的 sessionId，由服务器校验权限。</p>
 */
public class ClientFileService {

    public static final String DEFAULT_FILE = "fish_real.txt";
    public static final String SCOPE_CURRENT_RESULT = "CURRENT_RESULT";
    public static final String SCOPE_ALL_DATA = "ALL_DATA";

    private final SocketClient socketClient;
    private final Supplier<String> sessionIdSupplier;

    public ClientFileService(SocketClient socketClient) {
        this(socketClient, () -> "");
    }

    /** 使用动态 sessionId 提供者构造，保证权限请求始终携带最新会话编号。 */
    public ClientFileService(SocketClient socketClient, Supplier<String> sessionIdSupplier) {
        this.socketClient = socketClient;
        this.sessionIdSupplier = sessionIdSupplier == null ? () -> "" : sessionIdSupplier;
    }

    /** 打开指定数据文件。 */
    public SocketClient.FileResult open(String fileName) throws FileException {
        return execute(MessageType.OPEN, fileNameData(fileName), "打开文件失败");
    }

    /** 保存当前完整工作数据。 */
    public SocketClient.FileResult save(String fileName) throws FileException {
        return execute(MessageType.SAVE, fileNameData(fileName), "保存失败");
    }

    /** 另存为新文件。 */
    public SocketClient.FileResult saveAs(String fileName) throws FileException {
        return execute(MessageType.SAVE_AS, fileNameData(fileName), "另存为失败");
    }

    /** 备份当前工作数据，文件名由服务器自动生成。 */
    public SocketClient.FileResult backup() throws FileException {
        return execute(MessageType.BACKUP, new LinkedHashMap<>(), "备份失败");
    }

    /** 从指定备份文件恢复数据。 */
    public SocketClient.FileResult restore(String fileName) throws FileException {
        return execute(MessageType.RESTORE, fileNameData(fileName), "恢复失败");
    }

    /** 导出当前查询结果（只包含当前表格中的鱼类资料）。 */
    public SocketClient.FileResult exportCurrentResult(String fileName, List<Fish> fishList) throws FileException {
        Map<String, Object> data = fileNameData(fileName);
        data.put("scope", SCOPE_CURRENT_RESULT);
        data.put("fishList", fishList == null ? List.of() : fishList);
        return execute(MessageType.EXPORT, data, "导出当前结果失败");
    }

    /** 下载服务器全部资料。 */
    public SocketClient.FileResult exportAllData(String fileName) throws FileException {
        Map<String, Object> data = fileNameData(fileName);
        data.put("scope", SCOPE_ALL_DATA);
        return execute(MessageType.EXPORT, data, "下载全部资料失败");
    }

    private Map<String, Object> fileNameData(String fileName) throws FileException {
        String safeName = validateFileName(fileName);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileName", safeName);
        return data;
    }

    private SocketClient.FileResult execute(MessageType type, Map<String, Object> data,
                                            String fallbackMessage) throws FileException {
        if (socketClient == null || !socketClient.isConnected()) {
            throw new FileException(0, "请先连接服务器");
        }
        Map<String, Object> payload = new LinkedHashMap<>(data);
        String sessionId = sessionIdSupplier.get();
        payload.put("sessionId", sessionId == null ? "" : sessionId.trim());
        SocketClient.FileResult result = socketClient.sendFileOperation(type, payload);
        if (result.success()) {
            return result;
        }
        String message = result.message() == null || result.message().isBlank()
                ? fallbackMessage : result.message();
        if (result.failureType() == SocketClient.FailureType.NOT_CONNECTED) {
            throw new FileException(0, "请先连接服务器", result.failureType());
        }
        throw new FileException(result.code(), message, result.failureType());
    }

    /**
     * 校验文件名是否为安全的相对文件名，防止路径穿越。
     * 允许中文、字母、数字、下划线、中划线和 .txt 等常见文件名字符。
     */
    public static String validateFileName(String fileName) throws FileException {
        String name = fileName == null ? "" : fileName.trim();
        if (name.isEmpty()) {
            throw new FileException(400, "文件名不能为空");
        }
        if (name.contains("/") || name.contains("\\") || name.contains("..")
                || name.matches("^[A-Za-z]:.*") || name.chars().anyMatch(Character::isISOControl)) {
            throw new FileException(400, "文件名不能包含路径穿越字符，请只输入文件名");
        }
        return name;
    }

    /** 文件操作失败时向界面层传递的异常，携带服务端状态码（0 表示本地校验/未连接）与失败类型。 */
    public static class FileException extends Exception {
        private final int code;
        private final SocketClient.FailureType failureType;

        public FileException(int code, String message) {
            this(code, message, null);
        }

        public FileException(int code, String message, SocketClient.FailureType failureType) {
            super(message);
            this.code = code;
            this.failureType = failureType;
        }

        public int getCode() {
            return code;
        }

        public SocketClient.FailureType getFailureType() {
            return failureType;
        }

        /** 是否为请求超时（客户端等待响应超过读超时时间）。 */
        public boolean isTimeout() {
            return failureType == SocketClient.FailureType.TIMEOUT;
        }
    }
}
