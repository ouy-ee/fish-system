package com.fish.client.util;

import javax.swing.JOptionPane;
import java.awt.Component;

/** 统一管理客户端中文提示，避免界面类重复编写 JOptionPane。 */
public final class DialogUtil {
    private DialogUtil() {
    }

    public static void showNicknameRequired(Component parent) {
        showWarning(parent, "昵称不能为空");
    }

    public static void showServerUnavailable(Component parent) {
        showServerUnavailable(parent, "127.0.0.1:8888");
    }

    /** 服务器未启动或不可达提示，address 为实际填写的服务器地址与端口。 */
    public static void showServerUnavailable(Component parent, String address) {
        String target = address == null || address.isBlank() ? "127.0.0.1:8888" : address.trim();
        showErrorWithTitle(parent, "服务器未启动或无法连接：" + target
                + "\n请确认服务器地址、端口及防火墙设置", "连接失败");
    }

    public static void showConnectionFailed(Component parent, String message) {
        showError(parent, message == null || message.isBlank() ? "连接失败" : message);
    }

    public static void showServerError(Component parent, String message) {
        showError(parent, message == null || message.isBlank() ? "服务器返回错误" : message);
    }

    public static void showConnectionSuccess(Component parent) {
        JOptionPane.showMessageDialog(parent, "连接成功", "提示", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void showConnectFirst(Component parent) {
        showWarning(parent, "请先连接服务器");
    }

    public static void showQueryFailed(Component parent, String message) {
        showErrorWithTitle(parent, message == null || message.isBlank() ? "查询失败" : message, "查询失败");
    }

    /** 表单前端校验失败提示。 */
    public static void showValidationError(Component parent, String message) {
        showWarning(parent, message == null || message.isBlank() ? "请检查填写内容" : message);
    }

    /** 未选择记录时的提示，action 为“修改”或“删除”。 */
    public static void showSelectRecordFirst(Component parent, String action) {
        showWarning(parent, "请先选择要" + action + "的鱼类资料");
    }

    /**
     * 删除二次确认。
     *
     * @return 用户点击“是”返回 true，取消或关闭返回 false
     */
    public static boolean showDeleteConfirm(Component parent, String id, String nameCn) {
        String target = id == null || id.isBlank() ? "" : "（" + id + (nameCn == null || nameCn.isBlank() ? "" : " / " + nameCn) + "）";
        int choice = JOptionPane.showConfirmDialog(parent,
                "确定要删除鱼类资料" + target + "吗？删除后不可恢复。",
                "删除确认", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        return choice == JOptionPane.YES_OPTION;
    }

    /** 根据服务端状态码给出中文提示，优先使用服务器返回的 message。 */
    public static String crudErrorMessage(int code, String serverMessage) {
        if (serverMessage != null && !serverMessage.isBlank()) {
            return serverMessage;
        }
        return switch (code) {
            case 400 -> "参数错误，请检查填写内容";
            case 404 -> "鱼类资料不存在";
            case 409 -> "鱼类编号已存在";
            case 500 -> "服务器错误，请稍后重试";
            default -> "操作失败，请稍后重试";
        };
    }

    public static void showOperationSuccess(Component parent, String message) {
        JOptionPane.showMessageDialog(parent,
                message == null || message.isBlank() ? "操作成功" : message,
                "提示", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void showOperationFailed(Component parent, String message) {
        String text = message == null || message.isBlank() ? "操作失败，请稍后重试" : message;
        // 会话失效类错误附可操作建议
        if (text.contains("会话") || text.contains("未登录") || text.contains("401")) {
            text = text + "\n请重新登录后再试。";
        }
        showErrorWithTitle(parent, text, "操作失败");
    }

    /**
     * 输入文件名的模态对话框。
     *
     * @return 用户确认后的文件名；取消返回 null
     */
    public static String showFileNameInput(Component parent, String title,
                                            String message, String initialValue) {
        Object input = JOptionPane.showInputDialog(parent, message, title,
                JOptionPane.QUESTION_MESSAGE, null, null, initialValue);
        return input == null ? null : String.valueOf(input);
    }

    /** 另存为覆盖当前正在编辑文件时的二次确认。 */
    public static boolean showOverwriteConfirm(Component parent, String fileName) {
        int choice = JOptionPane.showConfirmDialog(parent,
                "目标文件“" + fileName + "”是当前正在编辑的文件，确定要覆盖吗？",
                "覆盖确认", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        return choice == JOptionPane.YES_OPTION;
    }

    /**
     * 退出前存在未保存修改时的提示。
     *
     * @return “保存”返回 YES_OPTION，“不保存”返回 NO_OPTION，“取消”返回 CANCEL_OPTION
     */
    public static int showSaveBeforeExitConfirm(Component parent) {
        return JOptionPane.showConfirmDialog(parent,
                "当前有未保存的修改，是否保存？",
                "退出确认", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    }

    /** 聊天、批注等协作操作失败提示。 */
    public static void showCooperationFailed(Component parent, String message) {
        showErrorWithTitle(parent,
                message == null || message.isBlank() ? "操作失败，请稍后重试" : message,
                "操作失败");
    }

    /** 鱼类对比选择错误提示（未选两条或选了同一条）。 */
    public static void showCompareSelectionError(Component parent, String message) {
        showWarning(parent, message == null || message.isBlank() ? "请选择两条不同的鱼类资料" : message);
    }

    /** 登录失败提示，优先使用服务器返回的中文原因（401 密码错误、403 账号禁用）。 */
    public static void showLoginFailed(Component parent, int code, String serverMessage) {
        String message = serverMessage;
        if (message == null || message.isBlank()) {
            message = switch (code) {
                case 401 -> "用户名或密码错误";
                case 403 -> "账号已被禁用";
                case 400 -> "用户名和密码不能为空";
                default -> "登录失败，请稍后重试";
            };
        }
        showErrorWithTitle(parent, message, "登录失败");
    }

    /** 根据状态码给出权限/会话失效的中文提示，优先使用服务器返回的 message。 */
    public static String authErrorMessage(int code, String serverMessage) {
        if (serverMessage != null && !serverMessage.isBlank()) {
            return serverMessage;
        }
        return switch (code) {
            case 401 -> "未登录或会话已失效，请重新登录";
            case 403 -> "当前角色没有执行该操作的权限";
            default -> "操作失败，请稍后重试";
        };
    }

    private static void showWarning(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "提示", JOptionPane.WARNING_MESSAGE);
    }

    private static void showErrorWithTitle(Component parent, String message, String title) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "连接失败", JOptionPane.ERROR_MESSAGE);
    }
}
