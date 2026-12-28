package com.fish.server.auth;

import com.fish.common.constant.SystemConstants;
import com.fish.common.protocol.Response;
import com.fish.server.config.ServerConfig;
import com.fish.server.model.Session;
import com.fish.server.model.User;
import com.fish.server.repository.UserRepository;
import com.fish.server.util.OperationLogService;
import com.fish.server.util.PasswordUtil;
import com.fish.server.util.ServerLogger;

import java.util.List;

/**
 * 认证服务。
 * 负责登录（校验用户名、密码哈希和账号状态，创建会话）、退出登录（销毁会话）
 * 以及向 ClientHandler 提供会话查询和权限判断。
 * 密码校验只比对 SHA-256 哈希，日志中不出现明文密码和完整 sessionId。
 */
public class AuthService {

    private final UserRepository userRepository;
    private final SessionManager sessionManager;

    public AuthService(UserRepository userRepository, SessionManager sessionManager) {
        this.userRepository = userRepository;
        this.sessionManager = sessionManager;
    }

    /**
     * 登录：校验用户名、密码和账号状态，成功后创建会话并返回登录信息。
     * 登录失败返回 401，禁用账号返回 403，参数缺失返回 400。
     *
     * @param username 登录用户名
     * @param password 明文密码（只用于哈希比对，不落日志、不保存）
     * @param clientId 登录时所在连接的 clientId，可以为 null
     */
    public Response<?> login(String username, String password, String clientId) {
        String normalized = username == null ? "" : username.trim();
        if (normalized.isEmpty() || password == null || password.isEmpty()) {
            ServerLogger.warn("登录参数缺失 clientId=" + clientId + " username=" + normalized);
            OperationLogService.logAuth(clientId, normalized, null, "LOGIN", "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, "用户名和密码不能为空", null);
        }

        User user = userRepository.findByUsername(normalized);
        if (user == null || !PasswordUtil.matches(password, user.getPasswordHash())) {
            ServerLogger.warn("登录失败 clientId=" + clientId + " username=" + normalized);
            OperationLogService.logAuth(clientId, normalized, null, "LOGIN", "FAILED");
            return new Response<>(ServerConfig.UNAUTHORIZED, "用户名或密码错误", null);
        }
        if (!user.isEnabled()) {
            ServerLogger.warn("禁用账号尝试登录 clientId=" + clientId + " username=" + normalized);
            OperationLogService.logAuth(clientId, user.getUsername(), user.getRole(), "LOGIN", "FAILED");
            return new Response<>(ServerConfig.FORBIDDEN, "账号已被禁用", null);
        }

        Session session = sessionManager.createSession(clientId, user);
        List<String> permissions = PermissionService.getPermissions(user.getRole());
        ServerLogger.info("登录成功 clientId=" + clientId + " username=" + user.getUsername()
                + " role=" + user.getRole());
        OperationLogService.logAuth(clientId, user.getUsername(), user.getRole(), "LOGIN", "SUCCESS");
        return new Response<>(SystemConstants.SUCCESS, "登录成功",
                new LoginData(session.getSessionId(), session.getClientId(),
                        user.getUsername(), user.getNickname(), user.getRole(), permissions));
    }

    /**
     * 退出登录：销毁会话，销毁后原 sessionId 不能继续调用需要权限的接口。
     * 会话不存在或已过期时视为已退出（幂等），同样返回成功。
     */
    public Response<?> logout(String sessionId) {
        Session session = sessionManager.getValidSession(sessionId);
        if (session == null) {
            ServerLogger.warn("退出登录但会话不存在或已过期");
            OperationLogService.logAuth(null, null, null, "LOGOUT", "FAILED");
            return new Response<>(SystemConstants.SUCCESS, "退出成功", null);
        }
        sessionManager.destroy(session.getSessionId());
        ServerLogger.info("退出登录 clientId=" + session.getClientId()
                + " username=" + session.getUsername() + " role=" + session.getRole());
        OperationLogService.logAuth(session.getClientId(), session.getUsername(), session.getRole(), "LOGOUT", "SUCCESS");
        return new Response<>(SystemConstants.SUCCESS, "退出成功", null);
    }

    /**
     * 查询有效会话，供 ClientHandler 权限校验使用。不存在或已过期返回 null。
     */
    public Session getValidSession(String sessionId) {
        return sessionManager.getValidSession(sessionId);
    }

    /**
     * 判断角色是否拥有指定权限，供 ClientHandler 权限校验使用。
     */
    public boolean hasPermission(String role, String permission) {
        return PermissionService.hasPermission(role, permission);
    }

    /**
     * LOGIN 成功响应数据。
     * 字段顺序与协议文档保持一致：sessionId、clientId、username、nickname、role、permissions。
     */
    private static class LoginData {
        private final String sessionId;
        private final String clientId;
        private final String username;
        private final String nickname;
        private final String role;
        private final List<String> permissions;

        LoginData(String sessionId, String clientId, String username, String nickname,
                  String role, List<String> permissions) {
            this.sessionId = sessionId;
            this.clientId = clientId;
            this.username = username;
            this.nickname = nickname;
            this.role = role;
            this.permissions = permissions;
        }
    }
}
