package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.network.SocketClient;
import com.fish.client.service.AuthClientService;
import com.fish.client.util.DialogUtil;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 登录窗口：输入用户名和密码连接服务器并完成 LOGIN。
 *
 * <p>仅在登录成功后才创建并显示 {@link MainFrame}；登录失败显示服务端返回的中文提示
 * （401 用户名或密码错误、403 账号已被禁用、400 参数错误），允许修改后重试。
 * 昵称可选，留空时以 CONNECT 登记的 username 作为聊天与批注昵称。</p>
 */
public class LoginFrame extends JFrame {

    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JTextField nicknameField = new JTextField(18);
    private final JButton loginButton = new JButton("登录");
    private final JLabel statusLabel = new JLabel("请输入账号密码后登录", SwingConstants.CENTER);

    private volatile boolean loggingIn;

    public LoginFrame() {
        super("海洋鱼类信息管理系统 - 登录");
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
    }

    private JPanel createContentPane() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(20, 28, 18, 28));
        root.add(createTitlePanel(), BorderLayout.NORTH);
        root.add(createFormPanel(), BorderLayout.CENTER);
        root.add(statusLabel, BorderLayout.SOUTH);
        return root;
    }

    private JPanel createTitlePanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        JLabel title = new JLabel("海洋鱼类信息管理系统");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        title.setForeground(new Color(24, 78, 119));
        JLabel subtitle = new JLabel("请使用分配的用户名和密码登录（服务器 127.0.0.1:8888）");
        subtitle.setForeground(new Color(95, 99, 104));
        panel.add(title, BorderLayout.NORTH);
        panel.add(subtitle, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createFormPanel() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(16, 20, 16, 20)));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(8, 8, 8, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 0;
        form.add(new JLabel("用户名："), c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(usernameField, c);

        c.gridx = 0;
        c.gridy = 1;
        c.weightx = 0;
        form.add(new JLabel("密码："), c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(passwordField, c);

        c.gridx = 0;
        c.gridy = 2;
        c.weightx = 0;
        form.add(new JLabel("昵称（可选）："), c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(nicknameField, c);

        c.gridx = 1;
        c.gridy = 3;
        c.fill = GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.EAST;
        loginButton.setPreferredSize(new Dimension(120, 32));
        form.add(loginButton, c);
        return form;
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
        String nickname = nicknameField.getText().trim();
        if (nickname.isEmpty()) {
            nickname = username;
        }
        final String finalNickname = nickname;
        loggingIn = true;
        loginButton.setEnabled(false);
        statusLabel.setText("正在连接并登录...");
        statusLabel.setForeground(new Color(24, 78, 119));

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
                statusLabel.setForeground(new Color(186, 48, 48));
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

    public JTextField getUsernameField() {
        return usernameField;
    }

    public JPasswordField getPasswordField() {
        return passwordField;
    }

    public JTextField getNicknameField() {
        return nicknameField;
    }

    public JButton getLoginButton() {
        return loginButton;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }
}
