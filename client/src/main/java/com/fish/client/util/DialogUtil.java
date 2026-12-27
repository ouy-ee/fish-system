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
        showError(parent, "服务器未启动，请先启动 127.0.0.1:8888 的服务端");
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
        showErrorWithTitle(parent,
                message == null || message.isBlank() ? "操作失败，请稍后重试" : message,
                "操作失败");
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
