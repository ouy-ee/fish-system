package com.fish.client.auth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 客户端登录会话上下文。
 *
 * <p>保存 LOGIN 成功返回的 sessionId、clientId、username、nickname、role 与 permissions，
 * 供需要权限的请求携带 sessionId，并供界面按角色控制菜单与按钮显示。
 * 注意：客户端的权限控制只用于改善体验，真正的权限判断由服务器完成。</p>
 */
public class SessionContext {

    private volatile String sessionId = "";
    private volatile String clientId = "";
    private volatile String username = "";
    private volatile String nickname = "";
    private volatile String role = "";
    private volatile Set<String> permissions = Collections.emptySet();

    /** 使用 LOGIN 响应数据更新会话。 */
    public void update(String sessionId, String clientId, String username,
                       String nickname, String role, List<String> permissions) {
        this.sessionId = nullToEmpty(sessionId);
        this.clientId = nullToEmpty(clientId);
        this.username = nullToEmpty(username);
        this.nickname = nullToEmpty(nickname);
        this.role = nullToEmpty(role);
        Set<String> copy = new LinkedHashSet<>();
        if (permissions != null) {
            for (String permission : permissions) {
                if (permission != null && !permission.isBlank()) {
                    copy.add(permission.trim());
                }
            }
        }
        this.permissions = Collections.unmodifiableSet(copy);
    }

    /** 退出登录或连接断开时清除会话信息。 */
    public void clear() {
        sessionId = "";
        clientId = "";
        username = "";
        nickname = "";
        role = "";
        permissions = Collections.emptySet();
    }

    public boolean isLoggedIn() {
        return !sessionId.isEmpty();
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    /** 按服务器返回的权限列表判断当前会话是否拥有指定权限。 */
    public boolean hasPermission(String permission) {
        return permission != null && permissions.contains(permission);
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public List<String> getPermissionList() {
        return new ArrayList<>(permissions);
    }

    public String getSessionId() {
        return sessionId;
    }

    public String getClientId() {
        return clientId;
    }

    public String getUsername() {
        return username;
    }

    public String getNickname() {
        return nickname;
    }

    public String getRole() {
        return role;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
