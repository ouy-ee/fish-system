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

    private static void showWarning(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "提示", JOptionPane.WARNING_MESSAGE);
    }

    private static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "连接失败", JOptionPane.ERROR_MESSAGE);
    }
}
