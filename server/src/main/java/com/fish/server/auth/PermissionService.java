package com.fish.server.auth;

import com.fish.server.model.User;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 权限服务：维护角色到权限集合的映射，权限判断只在这里完成。
 *
 * 权限矩阵（与《第六阶段任务》第 3 节一致）：
 * USER：查询、详情、聊天、批注、刷新
 * ADMIN：USER 的全部权限 + 增删改、文件管理（打开/保存/另存为/备份/恢复/导出）、查看服务器日志
 *
 * 服务器根据 role 判断权限，客户端隐藏按钮不能代替服务器端权限校验。
 */
public class PermissionService {

    /** 查询鱼类 */
    public static final String PERM_QUERY = "QUERY";
    /** 查看详情、图片和对比 */
    public static final String PERM_GET_DETAIL = "GET_DETAIL";
    /** 聊天 */
    public static final String PERM_CHAT = "CHAT";
    /** 批注 */
    public static final String PERM_ANNOTATION = "ANNOTATION";
    /** 刷新服务器数据 */
    public static final String PERM_REFRESH = "REFRESH";
    /** 新增鱼类 */
    public static final String PERM_ADD = "ADD";
    /** 修改鱼类 */
    public static final String PERM_UPDATE = "UPDATE";
    /** 删除鱼类 */
    public static final String PERM_DELETE = "DELETE";
    /** 打开数据文件 */
    public static final String PERM_OPEN = "OPEN";
    /** 保存数据 */
    public static final String PERM_SAVE = "SAVE";
    /** 另存为 */
    public static final String PERM_SAVE_AS = "SAVE_AS";
    /** 备份 */
    public static final String PERM_BACKUP = "BACKUP";
    /** 恢复备份 */
    public static final String PERM_RESTORE = "RESTORE";
    /** 导出数据 */
    public static final String PERM_EXPORT = "EXPORT";
    /** 查看服务器日志 */
    public static final String PERM_VIEW_LOGS = "VIEW_LOGS";

    /** USER 拥有的权限（顺序即登录响应中 permissions 的返回顺序） */
    private static final List<String> USER_PERMISSIONS = List.of(
            PERM_QUERY, PERM_GET_DETAIL, PERM_CHAT, PERM_ANNOTATION, PERM_REFRESH);

    /** 全部权限，ADMIN 拥有 */
    private static final List<String> ALL_PERMISSIONS = List.of(
            PERM_QUERY, PERM_GET_DETAIL, PERM_CHAT, PERM_ANNOTATION, PERM_REFRESH,
            PERM_ADD, PERM_UPDATE, PERM_DELETE,
            PERM_OPEN, PERM_SAVE, PERM_SAVE_AS, PERM_BACKUP, PERM_RESTORE, PERM_EXPORT,
            PERM_VIEW_LOGS);

    /** 角色 -> 权限列表 */
    private static final Map<String, List<String>> ROLE_PERMISSIONS = new LinkedHashMap<>();

    static {
        ROLE_PERMISSIONS.put(User.ROLE_USER, USER_PERMISSIONS);
        ROLE_PERMISSIONS.put(User.ROLE_ADMIN, ALL_PERMISSIONS);
    }

    private PermissionService() {
    }

    /**
     * 判断角色是否拥有指定权限。未知角色一律没有权限。
     */
    public static boolean hasPermission(String role, String permission) {
        if (role == null || permission == null) {
            return false;
        }
        List<String> permissions = ROLE_PERMISSIONS.get(role);
        return permissions != null && permissions.contains(permission);
    }

    /**
     * 返回角色的全部权限（副本），未知角色返回空列表。
     * 用于 LOGIN 响应中的 permissions 字段。
     */
    public static List<String> getPermissions(String role) {
        List<String> permissions = ROLE_PERMISSIONS.get(role);
        return permissions == null ? new ArrayList<>() : new ArrayList<>(permissions);
    }
}
