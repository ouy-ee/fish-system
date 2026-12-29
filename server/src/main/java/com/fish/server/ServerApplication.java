package com.fish.server;

import com.fish.server.auth.AuthService;
import com.fish.server.auth.SessionManager;
import com.fish.server.config.ServerConfig;
import com.fish.server.log.LogQueryService;
import com.fish.server.network.ClientHandler;
import com.fish.server.network.ClientSessionManager;
import com.fish.server.repository.FishFileRepository;
import com.fish.server.repository.UserRepository;
import com.fish.server.service.AnnotationService;
import com.fish.server.service.ChatService;
import com.fish.server.service.FileService;
import com.fish.server.service.FishService;
import com.fish.server.util.ServerLogger;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * 服务器启动入口。
 * 启动流程：
 * 创建日志目录 -> 启动日志系统 -> 加载鱼类数据 -> 加载用户数据
 * -> 监听 BIND_HOST:DEFAULT_PORT -> 循环 accept() -> 为每个客户端创建 ClientHandler 线程 -> 继续等待下一个客户端。
 */
public class ServerApplication {

    public static void main(String[] args) {
        // 1. 创建 logs 目录并启动日志系统
        ServerLogger.init();

        // 2. 创建 data、backup、export 目录
        FishFileRepository repository = new FishFileRepository();
        FileService fileService = new FileService(repository);
        try {
            fileService.init();
        } catch (IOException e) {
            ServerLogger.error("数据目录创建失败", e);
            return;
        }

        // 3. 加载鱼类数据，全部读取成功后才替换服务器当前资料
        FishService fishService = new FishService(repository, fileService);
        try {
            fishService.init();
            ServerLogger.info("鱼类数据加载成功，共 " + fishService.findAll().size() + " 条");
        } catch (IOException e) {
            // 数据文件缺失或格式错误：记录明确错误后退出
            ServerLogger.error("鱼类数据加载失败，请检查 " + ServerConfig.DATA_FILE, e);
            return;
        }

        // 4. 加载用户数据，用户名重复或格式错误时退出
        UserRepository userRepository = new UserRepository();
        try {
            userRepository.load();
            ServerLogger.info("用户数据加载成功，共 " + userRepository.count() + " 个用户");
        } catch (IOException e) {
            ServerLogger.error("用户数据加载失败，请检查 " + ServerConfig.USERS_FILE, e);
            return;
        }

        // 5. 创建聊天、批注、认证和日志查询服务，供所有 ClientHandler 共享
        ClientSessionManager sessionManager = ClientSessionManager.getInstance();
        ChatService chatService = new ChatService(sessionManager, SessionManager.getInstance());
        AnnotationService annotationService = new AnnotationService(repository);
        AuthService authService = new AuthService(userRepository, SessionManager.getInstance());
        LogQueryService logQueryService = new LogQueryService();

        // 6. 创建 ServerSocket，绑定所有网卡监听默认端口，局域网其他设备可以连接
        ServerSocket serverSocket;
        try {
            serverSocket = new ServerSocket(ServerConfig.DEFAULT_PORT, 50,
                    InetAddress.getByName(ServerConfig.BIND_HOST));
        } catch (IOException e) {
            // 端口被占用等启动期致命错误：记录日志后退出
            ServerLogger.error("服务器启动失败，端口不可用，端口：" + ServerConfig.DEFAULT_PORT, e);
            return;
        }

        ServerLogger.info("服务器已启动");
        ServerLogger.info("监听地址：" + ServerConfig.BIND_HOST);
        ServerLogger.info("监听端口：" + ServerConfig.DEFAULT_PORT);
        ServerLogger.info("等待客户端连接...");

        // 7. 循环等待客户端连接，服务器异常时记录日志，不直接结束程序
        while (true) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket, fishService, fileService,
                        chatService, annotationService, authService, logQueryService);
                new Thread(handler, "client-handler-" + socket.getPort()).start();
            } catch (IOException e) {
                ServerLogger.error("等待客户端连接异常", e);
                // 短暂休眠，避免异常连续出现时忙循环
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }
}
