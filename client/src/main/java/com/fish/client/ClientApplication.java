package com.fish.client;

import com.fish.client.ui.MainFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** 客户端程序入口。 */
public final class ClientApplication {
    private ClientApplication() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }
}
