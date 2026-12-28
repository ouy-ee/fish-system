package com.fish.client.util;

import com.fish.client.auth.SessionContext;
import com.fish.client.ui.menu.FileMenuBar;
import com.fish.client.ui.panel.FishListPanel;

/**
 * 角色权限界面控制工具。
 *
 * <p>按 LOGIN 返回的 permissions 控制菜单和按钮的可见/可用状态，仅用于改善用户体验；
 * 所有权限最终都由服务器在执行接口前校验，隐藏按钮不能代替服务端权限判断。</p>
 */
public final class PermissionViewUtil {

    public static final String PERM_QUERY = "QUERY";
    public static final String PERM_GET_DETAIL = "GET_DETAIL";
    public static final String PERM_CHAT = "CHAT";
    public static final String PERM_ANNOTATION = "ANNOTATION";
    public static final String PERM_REFRESH = "REFRESH";
    public static final String PERM_ADD = "ADD";
    public static final String PERM_UPDATE = "UPDATE";
    public static final String PERM_DELETE = "DELETE";
    public static final String PERM_OPEN = "OPEN";
    public static final String PERM_SAVE = "SAVE";
    public static final String PERM_SAVE_AS = "SAVE_AS";
    public static final String PERM_BACKUP = "BACKUP";
    public static final String PERM_RESTORE = "RESTORE";
    public static final String PERM_EXPORT = "EXPORT";
    public static final String PERM_VIEW_LOGS = "VIEW_LOGS";

    private PermissionViewUtil() {
    }

    public static boolean hasPermission(SessionContext session, String permission) {
        return session != null && session.hasPermission(permission);
    }

    /** 按角色权限控制新增、修改、删除按钮的可用状态（与忙碌状态叠加，不被覆盖）。 */
    public static void applyToFishListPanel(FishListPanel panel, SessionContext session) {
        if (panel == null) {
            return;
        }
        panel.setPermissionPredicate(permission -> hasPermission(session, permission));
    }

    /** 按角色权限控制文件菜单各项目的可用状态。 */
    public static void applyToFileMenuBar(FileMenuBar menu, SessionContext session) {
        if (menu == null) {
            return;
        }
        menu.applyPermissions(permission -> hasPermission(session, permission));
    }

    /** 用于界面展示的角色中文名称。 */
    public static String roleDisplayName(String role) {
        if ("ADMIN".equals(role)) {
            return "管理员（ADMIN）";
        }
        if ("USER".equals(role)) {
            return "普通用户（USER）";
        }
        return role == null || role.isBlank() ? "未知角色" : role;
    }
}
