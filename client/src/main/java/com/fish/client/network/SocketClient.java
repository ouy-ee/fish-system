package com.fish.client.network;

import com.fish.client.model.ChatMessage;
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
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 客户端网络层：负责 CONNECT、QUERY 查询、ADD / UPDATE / DELETE 增删改、
 * OPEN / SAVE / SAVE_AS / BACKUP / RESTORE / EXPORT 文件操作，以及第五阶段的
 * REFRESH / CHAT / ANNOTATION / GET_DETAIL 协作请求。
 *
 * <p>一个连接只由单一后台接收线程持续读取 {@link BufferedReader}：同步响应通过队列交还
 * 等待线程，服务器主动推送的聊天广播等事件分发给 {@link ServerMessageListener}。
 * 这样既避免多线程读同一输入流造成消息错位，也支持异步广播。本类不触碰 Swing 组件。</p>
 *
 * <p>协议以 docs/API.md 为准：CHAT 广播的响应 data 带
 * {@code type=CHAT_MESSAGE} 以及 {@code nickname, message, sendTime}；
 * 同时兼容不带 type 字段的历史格式。</p>
 */
public class SocketClient implements AutoCloseable {
    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 8888;
    private static final int READ_TIMEOUT_SECONDS = 10;
    private static final int CONNECT_TIMEOUT_MS = 10000;

    private final Gson gson = new Gson();
    private final BlockingQueue<String> responseQueue = new LinkedBlockingQueue<>(); //阻塞队列
    private final List<ServerMessageListener> listeners = new CopyOnWriteArrayList<>();

    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;
    private Thread readerThread;
    private volatile String connectedHost = DEFAULT_HOST;
    private volatile int connectedPort = DEFAULT_PORT;

    private volatile boolean awaitingResponse;
    private volatile boolean closing;

    /** 返回本次连接使用的服务器地址与端口（如 192.168.1.100:8888）。 */
    public String getServerAddress() {
        return connectedHost + ":" + connectedPort;
    }

    /** 注册服务器主动推送消息监听器（线程安全，可注册多个）。 */
    public void addMessageListener(ServerMessageListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /** 移除监听器。 */
    public void removeMessageListener(ServerMessageListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    /**
     * 连接服务器并发送 CONNECT 请求。失败时返回失败结果，不把网络异常抛给 UI 线程。
     */
    public ConnectResult connect(String nickname) {
        return connect(DEFAULT_HOST, DEFAULT_PORT, nickname);
    }

    /**
     * 可指定服务器地址与端口的连接入口，供登录界面按用户输入连接局域网服务器。
     */
    public ConnectResult connect(String host, int port, String nickname) {
        close();
        closing = false;
        String safeHost = host == null || host.isBlank() ? DEFAULT_HOST : host.trim();
        connectedHost = safeHost;
        connectedPort = port;
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(safeHost, port), CONNECT_TIMEOUT_MS);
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
                return result;
            }
            startReaderThread();
            return result;
        } catch (ConnectException e) {
            close();
            return ConnectResult.failure(FailureType.SERVER_UNAVAILABLE, "服务器未启动或无法连接");
        } catch (SocketTimeoutException e) {
            close();
            return ConnectResult.failure(FailureType.CONNECTION_FAILED, "连接超时，请检查服务器地址和端口");
        } catch (IOException e) {
            close();
            return ConnectResult.failure(FailureType.CONNECTION_FAILED, "连接失败：" + safeMessage(e));
        } catch (RuntimeException e) {
            close();
            return ConnectResult.failure(FailureType.SERVER_ERROR, "服务器返回数据格式错误");
        }
    }

    /** 启动唯一的后台接收线程，持续读取服务器消息并分发同步响应与异步事件。 */
    private void startReaderThread() {
        BufferedReader input = reader;
        if (input == null) {
            return;
        }
        readerThread = new Thread(() -> readLoop(input), "fish-socket-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }
//    读取循环
    private void readLoop(BufferedReader input) {
        while (!closing) {
            String line;
            try {
                line = input.readLine();
            } catch (IOException e) {
                if (!closing) {
                    notifyConnectionLost("与服务器的连接已断开：" + safeMessage(e));
                }
                return;
            }
            if (line == null) {
                if (!closing) {
                    notifyConnectionLost("与服务器的连接已断开，请重新连接");
                }
                return;
            }
            if (!line.isBlank()) {
                dispatchLine(line);
            }
        }
    }

    /** 分发一行服务器消息：聊天广播走监听器并展示，CHAT_ACK 及普通响应交还等待线程。 */
    private void dispatchLine(String line) {
        try {
            JsonObject response = JsonParser.parseString(line).getAsJsonObject();
            JsonElement dataElement = response.get("data");
            JsonObject data = dataElement != null && dataElement.isJsonObject()
                    ? dataElement.getAsJsonObject() : null;
            String topLevelType = getString(response, "type", "");
            // docs/API.md：新版聊天广播 data 为
            // {event:"CHAT_MESSAGE", messageId, senderId, username, nickname, content, sendTime}
            String eventType = getString(data, "event", getString(data, "type", topLevelType));

            // 聊天广播由接收线程识别并分发给监听器；同时兼容历史 {nickname, message} 格式。
            boolean chatLike = data != null && data.has("message") && data.has("nickname");
            boolean chatEvent = "CHAT_MESSAGE".equals(eventType) || chatLike;
            if (chatEvent) {
                String content = getString(data, "content", getString(data, "message", ""));
                ChatMessage message = new ChatMessage(
                        getString(data, "messageId", ""),
                        getString(data, "nickname", ""),
                        content,
                        getString(data, "sendTime", ""));
                if (!message.message().isEmpty()) {
                    for (ServerMessageListener listener : listeners) {
                        try {
                            listener.onChatMessage(message);
                        } catch (RuntimeException ignored) {
                            // 单个监听器异常不影响其他监听器与接收线程
                        }
                    }
                }
                // CHAT_MESSAGE 是异步推送事件，只走监听器，绝不进入响应队列；
                // CHAT 请求的同步确认由 CHAT_ACK 承担，避免广播污染 QUERY/REFRESH 或造成重复展示。
                return;
            }

            responseQueue.offer(line);
            if (!awaitingResponse) {
                for (ServerMessageListener listener : listeners) {
                    try {
                        listener.onServerEvent(eventType, data);
                    } catch (RuntimeException ignored) {
                        // 同上
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // 单条消息格式错误不影响接收线程继续工作
        }
    }

    private void notifyConnectionLost(String reason) {
        if (closing) {
            return;
        }
        close();
        for (ServerMessageListener listener : listeners) {
            try {
                listener.onConnectionLost(reason);
            } catch (RuntimeException ignored) {
                // 同上
            }
        }
    }

    /**
     * 在已建立的连接上发送一个请求并等待接收线程交付的响应行。
     * 未连接、超时或连接断开时返回 null 与对应失败类型；超时不关闭连接。
     */
    private synchronized RequestOutcome exchange(MessageType type, Map<String, Object> data,
                                                 long timeoutSeconds) {
        if (!isConnected() || reader == null || writer == null) {
            return new RequestOutcome(null, FailureType.NOT_CONNECTED, "请先连接服务器", 0);
        }
        Request request = new Request();
        request.setType(type);
        request.setData(data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data));
        responseQueue.clear();
        awaitingResponse = true;
        try {
            writer.println(gson.toJson(request));
            writer.flush(); //冲洗
            String line = responseQueue.poll(timeoutSeconds, TimeUnit.SECONDS);
            if (line == null) {
                return new RequestOutcome(null, FailureType.TIMEOUT, "请求超时，请稍后重试", 0);
            }
            return new RequestOutcome(line, null, null, 0);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new RequestOutcome(null, FailureType.CONNECTION_FAILED, "请求被中断", 0);
        } catch (RuntimeException e) {
            return new RequestOutcome(null, FailureType.SERVER_ERROR, "服务器返回数据格式错误", 0);
        } finally {
            awaitingResponse = false;
        }
    }

    private RequestOutcome exchange(MessageType type, Map<String, Object> data) {
        return exchange(type, data, READ_TIMEOUT_SECONDS);
    }

    /** 发送 REFRESH / CHAT / ANNOTATION / GET_DETAIL 等请求并返回通用响应结果。 */
    public synchronized ResponseResult sendRequest(MessageType type, Map<String, Object> data) {
        return sendRequest(type, data, READ_TIMEOUT_SECONDS);
    }

    /** 可指定等待超时秒数的通用请求入口（例如 CHAT 广播型请求使用较短超时）。 */
    public synchronized ResponseResult sendRequest(MessageType type, Map<String, Object> data,
                                                   int timeoutSeconds) {
        RequestOutcome outcome = exchange(type, data, timeoutSeconds);
        if (outcome.line() == null) {
            return ResponseResult.failure(outcome.failureType(), outcome.message(), outcome.code());
        }
        return parseGenericResponse(outcome.line());
    }

    private ResponseResult parseGenericResponse(String line) {
        JsonObject response = JsonParser.parseString(line).getAsJsonObject();
        int code = response.has("code") && !response.get("code").isJsonNull()
                ? response.get("code").getAsInt() : 500;
        String message = response.has("message") && !response.get("message").isJsonNull()
                ? response.get("message").getAsString() : "服务器未返回提示信息";
        JsonElement data = response.get("data");
        if (code != 200) {
            return ResponseResult.failure(FailureType.SERVER_ERROR, message, code);
        }
        return ResponseResult.success(message, data, code);
    }

    /**
     * 在已建立的 CONNECT 连接上发送 QUERY 请求并读取鱼类列表。
     *
     * <p>使用 synchronized 保证同一 Socket 上一次只处理一个请求，避免响应串线。</p>
     */
    public synchronized QueryResult query(Map<String, Object> condition) {
        RequestOutcome outcome = exchange(MessageType.QUERY, condition);
        if (outcome.line() == null) {
            return QueryResult.failure(outcome.failureType(), outcome.message(), outcome.code());
        }
        return parseQueryResponse(outcome.line());
    }

    /**
     * 在已建立的 CONNECT 连接上发送 ADD / UPDATE / DELETE 请求并读取响应。
     */
    public synchronized MutationResult sendMutation(MessageType type, Map<String, Object> data) {
        RequestOutcome outcome = exchange(type, data);
        if (outcome.line() == null) {
            return MutationResult.failure(outcome.failureType(), outcome.message(), outcome.code());
        }
        return parseMutationResponse(outcome.line());
    }

    /**
     * 在已建立的 CONNECT 连接上发送文件操作请求
     * （OPEN / SAVE / SAVE_AS / BACKUP / RESTORE / EXPORT）并读取响应中的 fileName 与 recordCount。
     */
    public synchronized FileResult sendFileOperation(MessageType type, Map<String, Object> data) {
        RequestOutcome outcome = exchange(type, data);
        if (outcome.line() == null) {
            return FileResult.failure(outcome.failureType(), outcome.message(), outcome.code());
        }
        return parseFileResponse(outcome.line());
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
        // 先关 socket 打断接收线程阻塞中的 readLine()，再关流，否则 reader.close() 会因
        // 输入流锁被接收线程持有而死锁。
        closing = true;
        awaitingResponse = false;
        responseQueue.clear();
        Socket currentSocket = socket;
        socket = null;
        closeQuietly(currentSocket);
        closeQuietly(reader);
        closeQuietly(writer);
        reader = null;
        writer = null;
        Thread thread = readerThread;
        readerThread = null;
        if (thread != null && thread != Thread.currentThread()) {
            thread.interrupt();
        }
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
        NOT_CONNECTED,
        TIMEOUT
    }

    /** 通用请求响应结果，data 保留服务器返回的原始 JSON 元素供服务层解析。 */
    public record ResponseResult(
            boolean success,
            String message,
            JsonElement data,
            int code,
            FailureType failureType) {

        public static ResponseResult success(String message, JsonElement data, int code) {
            return new ResponseResult(true, message, data, code, null);
        }

        public static ResponseResult failure(FailureType type, String message) {
            return failure(type, message, 0);
        }

        public static ResponseResult failure(FailureType type, String message, int code) {
            return new ResponseResult(false, message, null, code, type);
        }
    }

    private record RequestOutcome(String line, FailureType failureType, String message, int code) {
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
