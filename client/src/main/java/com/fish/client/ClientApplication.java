package com.fish.client;

import com.fish.client.ui.LoginFrame;
import com.fish.client.ui.util.UIStyle;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** 客户端程序入口：先显示登录窗口，登录成功后进入主界面。 */
public final class ClientApplication {
    private ClientApplication() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            UIStyle.installGlobalStyle();
            LoginFrame loginFrame = new LoginFrame();
            loginFrame.setVisible(true);
        });
    }
}
