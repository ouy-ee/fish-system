package com.fish.server.model;

/**
 * 用户模型，对应 data/users.json 中的一条用户记录。
 * passwordHash 保存 SHA-256 哈希，服务器和日志中都不出现明文密码。
 */
public class User {

    /** 普通用户角色，可以查询和协作 */
    public static final String ROLE_USER = "USER";
    /** 管理员角色，拥有全部管理权限 */
    public static final String ROLE_ADMIN = "ADMIN";

    /** 登录用户名，必须唯一 */
    private String username;
    /** 密码的 SHA-256 哈希值（十六进制小写） */
    private String passwordHash;
    /** 显示昵称 */
    private String nickname;
    /** 角色：USER 或 ADMIN */
    private String role;
    /** 是否允许登录，缺省为 true */
    private boolean enabled = true;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
