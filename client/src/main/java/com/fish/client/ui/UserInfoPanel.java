package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.util.PermissionViewUtil;

import javax.swing.*;
import java.awt.*;

/**
 * 当前登录用户信息面板：显示昵称、用户名、角色与连接编号，并提供退出登录按钮。
 */
public class UserInfoPanel extends JPanel {

    private final JLabel userLabel = new JLabel("未登录");
    private final JLabel roleLabel = new JLabel("角色：-");
    private final JButton logoutButton = new JButton("退出登录");

    public UserInfoPanel(SessionContext session, Runnable onLogout) {
        setLayout(new BorderLayout(10, 0));
        JPanel labels = new JPanel(new GridLayout(1, 2, 12, 0));
        userLabel.setFont(userLabel.getFont().deriveFont(Font.BOLD));
        labels.add(userLabel);
        labels.add(roleLabel);
        add(labels, BorderLayout.CENTER);
        add(logoutButton, BorderLayout.EAST);
        logoutButton.addActionListener(event -> {
            if (onLogout != null) {
                onLogout.run();
            }
        });
        update(session);
    }

    /** 按当前会话刷新展示信息。 */
    public void update(SessionContext session) {
        if (session == null || !session.isLoggedIn()) {
            userLabel.setText("未登录");
            roleLabel.setText("角色：-");
            logoutButton.setEnabled(false);
            return;
        }
        String displayName = session.getNickname().isEmpty()
                ? session.getUsername() : session.getNickname();
        String suffix = session.getNickname().isEmpty() || session.getNickname().equals(session.getUsername())
                ? "" : "（" + session.getUsername() + "）";
        String clientSuffix = session.getClientId().isEmpty() ? "" : " · " + session.getClientId();
        userLabel.setText(displayName + suffix + clientSuffix);
        roleLabel.setText("角色：" + PermissionViewUtil.roleDisplayName(session.getRole()));
        logoutButton.setEnabled(true);
    }

    public JLabel getUserLabel() {
        return userLabel;
    }

    public JLabel getRoleLabel() {
        return roleLabel;
    }

    public JButton getLogoutButton() {
        return logoutButton;
    }
}
