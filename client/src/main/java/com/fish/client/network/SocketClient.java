package com.fish.client.network;

import com.fish.common.model.Fish;
import com.fish.common.protocol.MessageType;
import com.fish.common.protocol.Request;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.io.*;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 负责客户端与服务端之间的 CONNECT 握手、QUERY 查询、ADD / UPDATE / DELETE 增删改
 * 以及 OPEN / SAVE / SAVE_AS / BACKUP / RESTORE / EXPORT 文件操作。
 *
 * <p>网络 IO 由调用方放到后台线程执行；本类不触碰 Swing 组件。</p>
 */
public class SocketClient implements AutoCloseable {
    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 8888;

    private final Gson gson = new Gson();
    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;

    /**
     * 连接服务器并发送 CONNECT 请求。失败时返回失败结果，不把网络异常抛给 UI 线程。
     */
    public ConnectResult connect(String nickname) {
        return connect(DEFAULT_HOST, DEFAULT_PORT, nickname);
    }

    /**
     * 可指定地址的连接入口，便于联调和自动化测试；正式客户端使用默认地址入口。
     */
    public ConnectResult connect(String host, int port, String nickname) {
        close();
        try {
            socket = new Socket(host, port);
            reader = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new PrintWriter(new OutputStreamWriter(
                    socket.getOutputStream(), StandardCharsets.UTF_8), true);

            Request request = new Request();
            request.setType(MessageType.CONNECT);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("nickname", nickname);
            request.setData(data);

            // PrintWriter 使用 UTF-8 输出，并通过 println + flush 保证一行一个 JSON。
            writer.println(gson.toJson(request));
            writer.flush();

            String line = reader.readLine();
            if (line == null || line.isBlank()) {
                close();
                return ConnectResult.failure(FailureType.CONNECTION_FAILED, "服务器未返回响应");
            }
            ConnectResult result = parseResponse(line);
            if (!result.success()) {
                close();
            }
            return result;
        } catch (ConnectException e) {
            close();
            return ConnectResult.failure(FailureType.SERVER_UNAVAILABLE, "服务器未启动或无法连接");
        } catch (IOException e) {
            close();
            return ConnectResult.failure(FailureType.CONNECTION_FAILED, "连接失败：" + safeMessage(e));
        } catch (RuntimeException e) {
            close();
            return ConnectResult.failure(FailureType.SERVER_ERROR, "服务器返回数据格式错误");
        }
    }

    /**
     * 在已建立的 CONNECT 连接上发送 QUERY 请求并读取鱼类列表。
     *
     * <p>使用 synchronized 保证同一 Socket 上一次只处理一个请求，避免响应串线。</p>
     */
    public synchronized QueryResult query(Map<String, Object> condition) {
        if (!isConnected() || reader == null || writer == null) {
            return QueryResult.failure(FailureType.NOT_CONNECTED, "请先连接服务器");
        }

        Request request = new Request();
        request.setType(MessageType.QUERY);
        request.setData(condition == null ? new LinkedHashMap<>() : new LinkedHashMap<>(condition));

        try {
            writer.println(gson.toJson(request));
            writer.flush();

            String line = reader.readLine();
            if (line == null || line.isBlank()) {
                close();
                return QueryResult.failure(FailureType.CONNECTION_FAILED, "与服务器的连接已断开，请重新连接");
            }
            return parseQueryResponse(line);
        } catch (IOException e) {
            close();
            return QueryResult.failure(FailureType.CONNECTION_FAILED, "查询失败，与服务器的连接已断开：" + safeMessage(e));
        } catch (RuntimeException e) {
            close();
            return QueryResult.failure(FailureType.SERVER_ERROR, "服务器返回数据格式错误");
        }
    }

    /**
     * 在已建立的 CONNECT 连接上发送 ADD / UPDATE / DELETE 请求并读取响应。
     *
     * <p>与 query 一致，使用 synchronized 保证同一 Socket 上一次只处理一个请求，避免响应串线。</p>
     */
    public synchronized MutationResult sendMutation(MessageType type, Map<String, Object> data) {
        if (!isConnected() || reader == null || writer == null) {
            return MutationResult.failure(FailureType.NOT_CONNECTED, "请先连接服务器");
        }

        Request request = new Request();
        request.setType(type);
        request.setData(data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data));

        try {
            writer.println(gson.toJson(request));
            writer.flush();

            String line = reader.readLine();
            if (line == null || line.isBlank()) {
                close();
                return MutationResult.failure(FailureType.CONNECTION_FAILED, "与服务器的连接已断开，请重新连接");
            }
            return parseMutationResponse(line);
        } catch (IOException e) {
            close();
            return MutationResult.failure(FailureType.CONNECTION_FAILED, "请求失败，与服务器的连接已断开：" + safeMessage(e));
        } catch (RuntimeException e) {
            close();
            return MutationResult.failure(FailureType.SERVER_ERROR, "服务器返回数据格式错误");
        }
    }

    /**
     * 在已建立的 CONNECT 连接上发送文件操作请求（OPEN / SAVE / SAVE_AS / BACKUP / RESTORE / EXPORT）
     * 并读取响应中的 fileName 与 recordCount。
     */
    public synchronized FileResult sendFileOperation(MessageType type, Map<String, Object> data) {
        if (!isConnected() || reader == null || writer == null) {
            return FileResult.failure(FailureType.NOT_CONNECTED, "请先连接服务器");
        }

        Request request = new Request();
        request.setType(type);
        request.setData(data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data));

        try {
            writer.println(gson.toJson(request));
            writer.flush();

            String line = reader.readLine();
            if (line == null || line.isBlank()) {
                close();
                return FileResult.failure(FailureType.CONNECTION_FAILED, "与服务器的连接已断开，请重新连接");
            }
            return parseFileResponse(line);
        } catch (IOException e) {
            close();
            return FileResult.failure(FailureType.CONNECTION_FAILED, "文件操作失败，与服务器的连接已断开：" + safeMessage(e));
        } catch (RuntimeException e) {
            close();
            return FileResult.failure(FailureType.SERVER_ERROR, "服务器返回数据格式错误");
        }
    }

    private FileResult parseFileResponse(String line) {
        JsonObject response = JsonParser.parseString(line).getAsJsonObject();
        int code = response.has("code") && !response.get("code").isJsonNull()
                ? response.get("code").getAsInt() : 500;
        String message = response.has("message") && !response.get("message").isJsonNull()
                ? response.get("message").getAsString() : "服务器未返回提示信息";

        String fileName = null;
        Integer recordCount = null;
        JsonElement dataElement = response.get("data");
        if (dataElement != null && dataElement.isJsonObject()) {
            JsonObject data = dataElement.getAsJsonObject();
            fileName = getString(data, "fileName", null);
            if (data.has("recordCount") && !data.get("recordCount").isJsonNull()) {
                try {
                    recordCount = data.get("recordCount").getAsInt();
                } catch (RuntimeException ignored) {
                    recordCount = null;
                }
            }
        }

        if (code != 200) {
            return FileResult.failure(FailureType.SERVER_ERROR, message, code);
        }
        return FileResult.success(message, fileName, recordCount, code);
    }

    private MutationResult parseMutationResponse(String line) {
        JsonObject response = JsonParser.parseString(line).getAsJsonObject();
        int code = response.has("code") && !response.get("code").isJsonNull()
                ? response.get("code").getAsInt() : 500;
        String message = response.has("message") && !response.get("message").isJsonNull()
                ? response.get("message").getAsString() : "服务器未返回提示信息";

        String id = null;
        JsonElement dataElement = response.get("data");
        if (dataElement != null && dataElement.isJsonObject()) {
            id = getString(dataElement.getAsJsonObject(), "id", null);
        }

        if (code != 200) {
            return MutationResult.failure(FailureType.SERVER_ERROR, message, code);
        }
        return MutationResult.success(message, id, code);
    }

    private QueryResult parseQueryResponse(String line) {
        JsonObject response = JsonParser.parseString(line).getAsJsonObject();
        int code = response.has("code") && !response.get("code").isJsonNull()
                ? response.get("code").getAsInt() : 500;
        String message = response.has("message") && !response.get("message").isJsonNull()
                ? response.get("message").getAsString() : "服务器未返回提示信息";

        if (code != 200) {
            return QueryResult.failure(FailureType.SERVER_ERROR, message, code);
        }

        JsonElement dataElement = response.get("data");
        if (dataElement == null || !dataElement.isJsonArray()) {
            return QueryResult.failure(FailureType.SERVER_ERROR, "服务器返回数据格式错误", code);
        }
        List<Fish> fishList = gson.fromJson(dataElement, new TypeToken<List<Fish>>() {}.getType());
        return QueryResult.success(message, fishList == null ? Collections.emptyList() : fishList, code);
    }

    private ConnectResult parseResponse(String line) {
        JsonObject response = JsonParser.parseString(line).getAsJsonObject();
        int code = response.has("code") && !response.get("code").isJsonNull()
                ? response.get("code").getAsInt() : 500;
        String message = response.has("message") && !response.get("message").isJsonNull()
                ? response.get("message").getAsString() : "服务器未返回提示信息";

        JsonObject data = null;
        JsonElement dataElement = response.get("data");
        if (dataElement != null && dataElement.isJsonObject()) {
            data = dataElement.getAsJsonObject();
        }

        if (code != 200) {
            return ConnectResult.failure(FailureType.SERVER_ERROR, message, code);
        }
        String serverName = getString(data, "serverName", "-");
        String serverVersion = getString(data, "serverVersion", "-");
        String clientId = getString(data, "clientId", "-");
        return ConnectResult.success(message, serverName, serverVersion, clientId, code);
    }

    private static String getString(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        String value = object.get(key).getAsString();
        return value.isBlank() ? fallback : value;
    }

    private static String safeMessage(IOException exception) {
        return exception.getMessage() == null || exception.getMessage().isBlank()
                ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    @Override
    public void close() {
        closeQuietly(reader);
        closeQuietly(writer);
        closeQuietly(socket);
        reader = null;
        writer = null;
        socket = null;
    }

    private static void closeQuietly(AutoCloseable resource) {
        if (resource == null) {
            return;
        }
        try {
            resource.close();
        } catch (Exception ignored) {
            // 关闭阶段不覆盖原始错误。
        }
    }

    public enum FailureType {
        SERVER_UNAVAILABLE,
        CONNECTION_FAILED,
        SERVER_ERROR,
        NOT_CONNECTED
    }

    /** ADD / UPDATE / DELETE 响应结果，id 为操作成功时服务器返回的目标鱼类编号。 */
    public record MutationResult(
            boolean success,
            String message,
            String id,
            int code,
            FailureType failureType) {

        public static MutationResult success(String message, String id, int code) {
            return new MutationResult(true, message, id, code, null);
        }

        public static MutationResult failure(FailureType type, String message) {
            return failure(type, message, 500);
        }

        public static MutationResult failure(FailureType type, String message, int code) {
            return new MutationResult(false, message, null, code, type);
        }
    }

    /** QUERY 响应结果，fishList 为查询成功时返回的鱼类列表（空结果为空列表而非错误）。 */
    public record QueryResult(
            boolean success,
            String message,
            List<Fish> fishList,
            int code,
            FailureType failureType) {

        public static QueryResult success(String message, List<Fish> fishList, int code) {
            return new QueryResult(true, message, fishList, code, null);
        }

        public static QueryResult failure(FailureType type, String message) {
            return failure(type, message, 500);
        }

        public static QueryResult failure(FailureType type, String message, int code) {
            return new QueryResult(false, message, Collections.emptyList(), code, type);
        }
    }

    /** 文件操作响应结果，fileName 和 recordCount 由服务器返回（部分操作如 BACKUP 可能无 recordCount）。 */
    public record FileResult(
            boolean success,
            String message,
            String fileName,
            Integer recordCount,
            int code,
            FailureType failureType) {

        public static FileResult success(String message, String fileName, Integer recordCount, int code) {
            return new FileResult(true, message, fileName, recordCount, code, null);
        }

        public static FileResult failure(FailureType type, String message) {
            return failure(type, message, 500);
        }

        public static FileResult failure(FailureType type, String message, int code) {
            return new FileResult(false, message, null, null, code, type);
        }
    }

    public record ConnectResult(
            boolean success,
            String message,
            String serverName,
            String serverVersion,
            String clientId,
            int code,
            FailureType failureType) {

        public static ConnectResult success(String message, String serverName,
                                             String serverVersion, String clientId, int code) {
            return new ConnectResult(true, message, serverName, serverVersion,
                    clientId, code, null);
        }

        public static ConnectResult failure(FailureType type, String message) {
            return failure(type, message, 500);
        }

        public static ConnectResult failure(FailureType type, String message, int code) {
            return new ConnectResult(false, message, "-", "-", "-", code, type);
        }
    }
}
