package com.fish.client.ui;

import com.fish.client.network.SocketClient;
import com.fish.client.util.DialogUtil;

import javax.swing.*;
import java.awt.*;
//窗口事件
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** CONNECT 阶段的客户端主界面。 */
public class MainFrame extends JFrame {

    private final JTextField nicknameField = new JTextField(20);
    private final JButton connectButton = new JButton("连接服务器");
    private final JLabel connectionStatusLabel = new JLabel("未连接");
    private final JLabel serverNameLabel = new JLabel("-");
    private final JLabel serverVersionLabel = new JLabel("-");
    //序列化
    private transient SocketClient socketClient;

    public MainFrame() {
        super("海洋鱼类信息管理系统");
//       如果后面程序开多个窗口，EXIT_ON_CLOSE 点任意一个窗口的叉都会直接退出整个程序
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(720, 420);
//        置中于屏幕中央
        setLocationRelativeTo(null);
        setContentPane(createContentPane());
        connectButton.addActionListener(event -> connectToServer());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (socketClient != null) {
                    socketClient.close();
                }
            }
        });
    }
//    通过将组件创建和布局逻辑与主窗口设置分离，保持界面初始化的简洁
    private JPanel createContentPane() {
        JPanel root = new JPanel(new BorderLayout(16, 16));
        root.setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        root.add(createTitlePanel(), BorderLayout.NORTH);
        root.add(createConnectionPanel(), BorderLayout.CENTER);
        root.add(createStatusPanel(), BorderLayout.SOUTH);
        return root;
    }

    private JPanel createTitlePanel() {
        JPanel panel = new JPanel(new BorderLayout());
        JLabel title = new JLabel("海洋鱼类信息管理系统");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 25f));
        title.setForeground(new java.awt.Color(24, 78, 119));
        JLabel subtitle = new JLabel("客户端连接控制台");
        subtitle.setForeground(new java.awt.Color(95, 99, 104));
        panel.add(title, BorderLayout.NORTH);
        panel.add(subtitle, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createConnectionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new java.awt.Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(28, 30, 28, 30)));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(10, 10, 10, 10);
        constraints.anchor = GridBagConstraints.WEST;

        constraints.gridx = 0;
        constraints.gridy = 0;
        panel.add(new JLabel("昵称："), constraints);
        constraints.gridx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        panel.add(nicknameField, constraints);
        constraints.gridx = 2;
        constraints.fill = GridBagConstraints.NONE;
        constraints.weightx = 0;
        panel.add(connectButton, constraints);

        constraints.gridx = 0;
        constraints.gridy = 1;
        panel.add(new JLabel("服务端地址："), constraints);
        constraints.gridx = 1;
        constraints.gridwidth = 2;
        panel.add(new JLabel("127.0.0.1:8888"), constraints);

        return panel;
    }

    private JPanel createStatusPanel() {
        JPanel panel = new JPanel(new GridLayout(1, 3, 12, 0));
        panel.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        panel.add(createStatusCard("连接状态", connectionStatusLabel));
        panel.add(createStatusCard("服务器名称", serverNameLabel));
        panel.add(createStatusCard("服务器版本", serverVersionLabel));
        return panel;
    }

    private JPanel createStatusCard(String title, JLabel valueLabel) {
        JPanel card = new JPanel(new BorderLayout(5, 5));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new java.awt.Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(9, 12, 9, 12)));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setForeground(new java.awt.Color(95, 99, 104));
        valueLabel.setHorizontalAlignment(SwingConstants.LEFT);
        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD));
        card.add(titleLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private void connectToServer() {
        String nickname = nicknameField.getText().trim();
        if (nickname.isBlank()) {
            DialogUtil.showNicknameRequired(this);
            return;
        }

        connectButton.setEnabled(false);
        connectionStatusLabel.setText("连接中...");
        Thread connectionThread = new Thread(() -> {
            SocketClient candidate = new SocketClient();
            SocketClient.ConnectResult result;
            try {
                result = candidate.connect(nickname);
            } catch (RuntimeException exception) {
                candidate.close();
                result = SocketClient.ConnectResult.failure(
                        SocketClient.FailureType.CONNECTION_FAILED, "连接失败");
            }
            SocketClient.ConnectResult finalResult = result;
            javax.swing.SwingUtilities.invokeLater(() -> applyConnectionResult(candidate, finalResult));
        }, "fish-connect-thread");
        connectionThread.setDaemon(true);
        connectionThread.start();
    }

    private void applyConnectionResult(SocketClient candidate, SocketClient.ConnectResult result) {
        if (result.success()) {
            if (socketClient != null) {
                socketClient.close();
            }
            socketClient = candidate;
            connectionStatusLabel.setText("已连接");
            connectionStatusLabel.setForeground(new java.awt.Color(28, 126, 74));
            serverNameLabel.setText(result.serverName());
            serverVersionLabel.setText(result.serverVersion());
            connectButton.setText("重新连接");
            connectButton.setEnabled(true);
            DialogUtil.showConnectionSuccess(this);
            return;
        }

        candidate.close();
        connectionStatusLabel.setText("未连接");
        connectionStatusLabel.setForeground(null);
        serverNameLabel.setText("-");
        serverVersionLabel.setText("-");
        connectButton.setEnabled(true);
        if (result.failureType() == SocketClient.FailureType.SERVER_UNAVAILABLE) {
            DialogUtil.showServerUnavailable(this);
        } else if (result.failureType() == SocketClient.FailureType.SERVER_ERROR) {
            DialogUtil.showServerError(this, result.message());
        } else {
            DialogUtil.showConnectionFailed(this, result.message());
        }
    }

    public JTextField getNicknameField() {
        return nicknameField;
    }

    public JButton getConnectButton() {
        return connectButton;
    }

    public JLabel getConnectionStatusLabel() {
        return connectionStatusLabel;
    }

    public JLabel getServerNameLabel() {
        return serverNameLabel;
    }

    public JLabel getServerVersionLabel() {
        return serverVersionLabel;
    }
}
