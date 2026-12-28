package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.PermissionViewUtil;

import javax.swing.*;
import java.awt.*;

/**
 * 当前登录用户信息面板：浅色顶栏上的用户名与角色徽章（纯文字）。
 * 退出登录按钮由主界面与刷新按钮同级并排放置，不再内嵌于本面板。
 */
public class UserInfoPanel extends JPanel {

    private final JLabel userLabel = new JLabel("未登录");
    private final JLabel roleLabel = new JLabel("角色：-");

    /** 兼容构造：退出登录逻辑由主界面统一处理，此处保留签名不改变调用方。 */
    public UserInfoPanel(SessionContext session, Runnable onLogout) {
        setOpaque(false);
        setLayout(new BorderLayout());

        JPanel texts = new JPanel(new GridLayout(2, 1, 0, 3));
        texts.setOpaque(false);
        userLabel.setFont(UIStyle.font(13, Font.BOLD));
        userLabel.setForeground(UIStyle.TEXT);
        userLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        roleLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        texts.add(userLabel);
        texts.add(roleLabel);
        add(texts, BorderLayout.CENTER);

        update(session);
    }

    /** 按当前会话刷新展示信息。 */
    public void update(SessionContext session) {
        if (session == null || !session.isLoggedIn()) {
            userLabel.setText("未登录");
            roleLabel.setText("角色：-");
            roleLabel.setForeground(UIStyle.TEXT_SECONDARY);
            UIStyle.styleRoleBadge(roleLabel, false);
            return;
        }
        String displayName = session.getNickname().isEmpty()
                ? session.getUsername() : session.getNickname();
        String suffix = session.getNickname().isEmpty() || session.getNickname().equals(session.getUsername())
                ? "" : "（" + session.getUsername() + "）";
        String clientSuffix = session.getClientId().isEmpty() ? "" : " · " + session.getClientId();
        userLabel.setText(displayName + suffix + clientSuffix);
        String role = session.getRole();
        roleLabel.setText("角色：" + PermissionViewUtil.roleDisplayName(role));
        UIStyle.styleRoleBadge(roleLabel, session.isAdmin());
    }

    public JLabel getUserLabel() {
        return userLabel;
    }

    public JLabel getRoleLabel() {
        return roleLabel;
    }
}
