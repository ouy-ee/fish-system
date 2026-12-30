package com.fish.client;

import com.fish.client.ui.LoginFrame;

import javax.swing.SwingUtilities;

/** 客户端程序入口：先显示登录窗口，登录成功后进入主界面。 */
public final class ClientApplication {
    public static void main(String[] args) {
//        将任务排队，以便在 Java 事件调度线程（EDT）上异步运行(当所有当前待处理的 UI 事件都处理完毕之后)
        SwingUtilities.invokeLater(() -> {
            LoginFrame loginFrame = new LoginFrame();
            loginFrame.setVisible(true);
        });
    }
}
