package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.network.SocketClient;
import com.fish.client.service.AuthClientService;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 登录窗口：选择角色并输入用户名和密码连接服务器并完成 LOGIN。
 *
 * <p>仅在登录成功后才创建并显示 {@link MainFrame}；登录失败显示服务端返回的中文提示
 * （401 用户名或密码错误、403 账号已被禁用、400 参数错误），允许修改后重试。
 * 表单按角色、用户名、密码顺序排列；CONNECT 登记昵称默认取用户名。
 * 角色选择为界面字段，实际权限以服务端账号角色为准。</p>
 *
 * <p>界面为居中的简洁白色圆角登录卡片，仅保留登录所需字段与按钮；
 * 输入框获得焦点显示主色描边，回车可登录，所有悬浮提示标签均已移除。</p>
 */
public class LoginFrame extends JFrame {

    private static final int FIELD_WIDTH = 360;

    private final JComboBox<String> roleCombo = new JComboBox<>(new String[]{"管理员", "用户"});
    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JButton loginButton = UIStyle.primaryButton("登录");
    private final JLabel statusLabel = new JLabel("请输入账号密码后登录");
    private final JLabel serverAddressLabel = new JLabel("服务器  "
            + SocketClient.DEFAULT_HOST + ":" + SocketClient.DEFAULT_PORT);

    private volatile boolean loggingIn;

    public LoginFrame() {
        super("海洋鱼类信息管理系统 - 登录");
        UIStyle.installGlobalStyle();
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setResizable(false);
        setContentPane(createContentPane());
        pack();
        setLocationRelativeTo(null);

        loginButton.addActionListener(event -> attemptLogin());
        passwordField.addActionListener(event -> attemptLogin());
        usernameField.addActionListener(event -> attemptLogin());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                dispose();
                System.exit(0);
            }
        });

        // 默认焦点落在角色选择框，Tab 顺序：角色 -> 用户名 -> 密码 -> 登录
        SwingUtilities.invokeLater(roleCombo::requestFocusInWindow);
    }

    private JPanel createContentPane() {
        JPanel root = new LoginBackdrop();
        root.setLayout(new GridBagLayout());
        root.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        root.setPreferredSize(new Dimension(560, 600));
        root.add(new LoginCard(createFormPanel()));
        return root;
    }

    private JPanel createFormPanel() {
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(40, 44, 32, 44));
        form.setPreferredSize(new Dimension(FIELD_WIDTH + 88, 510));

        JLabel title = new JLabel("欢迎登录");
        title.setFont(UIStyle.font(27, Font.BOLD));
        title.setForeground(UIStyle.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel subtitle = new JLabel("登录后管理鱼类资料、协作沟通与数据文件");
        subtitle.setFont(UIStyle.font(12, Font.PLAIN));
        subtitle.setForeground(UIStyle.TEXT_SECONDARY);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        UIStyle.styleText(usernameField, 14, 10);
        UIStyle.styleText(passwordField, 14, 10);
        UIStyle.styleCombo(roleCombo);
        passwordField.setEchoChar('\u2022');
        for (JTextField field : new JTextField[]{usernameField, passwordField}) {
            field.setAlignmentX(Component.LEFT_ALIGNMENT);
            field.setPreferredSize(new Dimension(FIELD_WIDTH, 42));
            field.setMaximumSize(new Dimension(FIELD_WIDTH, 42));
        }
        roleCombo.setAlignmentX(Component.LEFT_ALIGNMENT);
        roleCombo.setPreferredSize(new Dimension(FIELD_WIDTH, 42));
        roleCombo.setMaximumSize(new Dimension(FIELD_WIDTH, 42));

        JPanel roleBlock = fieldBlock("角色", true, roleCombo);
        JPanel usernameBlock = fieldBlock("用户名", true, usernameField);
        JPanel passwordBlock = fieldBlock("密码", true, passwordField);

        loginButton.setFont(UIStyle.font(14, Font.BOLD));
        loginButton.setBorder(BorderFactory.createEmptyBorder(11, 18, 11, 18));
        loginButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        loginButton.setPreferredSize(new Dimension(FIELD_WIDTH, 46));
        loginButton.setMaximumSize(new Dimension(FIELD_WIDTH, 46));
        loginButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        statusLabel.setFont(UIStyle.font(12, Font.PLAIN));
        statusLabel.setForeground(UIStyle.TEXT_SECONDARY);
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        statusLabel.setMaximumSize(new Dimension(FIELD_WIDTH, 30));

        serverAddressLabel.setFont(UIStyle.font(11, Font.PLAIN));
        serverAddressLabel.setForeground(UIStyle.TEXT_SECONDARY);
        serverAddressLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        serverAddressLabel.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
        serverAddressLabel.setMaximumSize(new Dimension(FIELD_WIDTH, 24));

        form.add(title);
        form.add(Box.createVerticalStrut(6));
        form.add(subtitle);
        form.add(Box.createVerticalStrut(26));
        form.add(roleBlock);
        form.add(Box.createVerticalStrut(14));
        form.add(usernameBlock);
        form.add(Box.createVerticalStrut(14));
        form.add(passwordBlock);
        form.add(Box.createVerticalStrut(20));
        form.add(loginButton);
        form.add(statusLabel);
        form.add(serverAddressLabel);
        return form;
    }

    /** 顶部字段标签 + 输入控件的组合块。 */
    private JPanel fieldBlock(String label, boolean required, JComponent field) {
        JPanel block = new JPanel(new BorderLayout(0, 7));
        block.setOpaque(false);
        block.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel labelRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        labelRow.setOpaque(false);
        JLabel title = new JLabel(label);
        title.setFont(UIStyle.font(13, Font.BOLD));
        title.setForeground(UIStyle.TEXT);
        labelRow.add(title);
        if (required) {
            JLabel star = new JLabel("*");
            star.setFont(UIStyle.font(14, Font.BOLD));
            star.setForeground(UIStyle.DANGER);
            labelRow.add(star);
        }
        block.add(labelRow, BorderLayout.NORTH);
        block.add(field, BorderLayout.CENTER);
        block.setMaximumSize(new Dimension(FIELD_WIDTH, block.getPreferredSize().height));
        return block;
    }

    private void attemptLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        if (username.isEmpty() || password.isEmpty()) {
            DialogUtil.showValidationError(this, "用户名和密码不能为空");
            return;
        }
        if (loggingIn) {
            return;
        }
        final String finalNickname = username;
        loggingIn = true;
        loginButton.setEnabled(false);
        statusLabel.setText("正在连接并登录...");
        statusLabel.setForeground(UIStyle.PRIMARY);

        Thread worker = new Thread(() -> loginInBackground(username, password, finalNickname),
                "fish-login-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private void loginInBackground(String username, String password, String finalNickname) {
        SocketClient candidate = new SocketClient();
        String errorMessage = null;
        int errorCode = 0;
        boolean serverUnavailable = false;
        SocketClient.ConnectResult connectResult = null;
        AuthClientService.LoginInfo info = null;
        try {
            connectResult = candidate.connect(finalNickname);
            if (!connectResult.success()) {
                serverUnavailable = connectResult.failureType() == SocketClient.FailureType.SERVER_UNAVAILABLE;
                errorMessage = connectResult.message();
                errorCode = connectResult.code();
            } else {
                info = new AuthClientService(candidate).login(username, password);
            }
        } catch (AuthClientService.AuthException e) {
            errorCode = e.getCode();
            errorMessage = e.getMessage();
        } catch (RuntimeException e) {
            errorMessage = "登录失败，请稍后重试";
            errorCode = 500;
        }

        SocketClient.ConnectResult finalConnect = connectResult;
        AuthClientService.LoginInfo finalInfo = info;
        String finalError = errorMessage;
        int finalCode = errorCode;
        boolean finalUnavailable = serverUnavailable;
        SwingUtilities.invokeLater(() -> {
            loggingIn = false;
            loginButton.setEnabled(true);
            if (finalInfo == null) {
                candidate.close();
                statusLabel.setText(finalError == null ? "登录失败" : finalError);
                statusLabel.setForeground(UIStyle.DANGER);
                if (finalUnavailable) {
                    DialogUtil.showServerUnavailable(this);
                } else {
                    DialogUtil.showLoginFailed(this, finalCode, finalError);
                }
                return;
            }
            SessionContext session = new SessionContext();
            session.update(finalInfo.sessionId(), finalInfo.clientId(),
                    finalInfo.username(), finalInfo.nickname(),
                    finalInfo.role(), finalInfo.permissions());
            MainFrame mainFrame = new MainFrame(session, candidate, finalConnect, finalNickname);
            mainFrame.setVisible(true);
            dispose();
        });
    }

    /** 页面底色：干净的浅蓝灰渐变，无额外装饰。 */
    private static class LoginBackdrop extends JPanel {
        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0, 0, UIStyle.color("#F8FBFC"),
                        getWidth(), getHeight(), UIStyle.color("#EAF3F7")));
                g2.fillRect(0, 0, getWidth(), getHeight());
            } finally {
                g2.dispose();
            }
        }
    }

    /** 承载登录表单的白色圆角卡片。 */
    private static class LoginCard extends JPanel {
        LoginCard(JComponent form) {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(null);
            add(form, BorderLayout.CENTER);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                g2.setColor(UIStyle.CARD_BG);
                g2.fillRoundRect(0, 0, w - 1, h - 1, 18, 18);
                g2.setColor(UIStyle.BORDER);
                g2.drawRoundRect(0, 0, w - 1, h - 1, 18, 18);
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    public JComboBox<String> getRoleCombo() {
        return roleCombo;
    }

    public JTextField getUsernameField() {
        return usernameField;
    }

    public JPasswordField getPasswordField() {
        return passwordField;
    }

    public JButton getLoginButton() {
        return loginButton;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }
}
