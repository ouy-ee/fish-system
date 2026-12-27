package com.fish.client.ui;

import com.fish.client.network.SocketClient;
import com.fish.client.ui.menu.FileMenuBar;
import com.fish.client.ui.panel.FishQueryPanel;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import java.util.List;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** 客户端主界面：上方为连接控制区，下方为鱼类查询与增删改区，顶部为文件管理菜单。 */
public class MainFrame extends JFrame {

    private final JTextField nicknameField = new JTextField(20);
    private final JButton connectButton = new JButton("连接服务器");
    private final JLabel connectionStatusLabel = new JLabel("未连接");
    private final JLabel serverNameLabel = new JLabel("-");
    private final JLabel serverVersionLabel = new JLabel("-");
    private final JLabel fileStatusLabel = new JLabel(FileMenuBar.FileState.SAVED.label());
    private final FishQueryPanel queryPanel = new FishQueryPanel(this::getSocketClient, this::markUnsaved);
    private final FileMenuBar fileMenuBar = new FileMenuBar(new FileMenuBar.Context() {
        @Override
        public SocketClient getSocketClient() {
            return MainFrame.this.getSocketClient();
        }

        @Override
        public List<Fish> getCurrentResult() {
            return queryPanel.getTableModel().getFishList();
        }

        @Override
        public Component getDialogParent() {
            return MainFrame.this;
        }

        @Override
        public void setFileStatusText(String text) {
            fileStatusLabel.setText(text == null ? "" : text);
        }

        @Override
        public void refreshAfterFileOperation() {
            queryPanel.refresh();
        }
    });

    private transient SocketClient socketClient;

    public MainFrame() {
        super("海洋鱼类信息管理系统");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setJMenuBar(fileMenuBar);
        setSize(980, 720);
        setMinimumSize(new Dimension(860, 620));
        setLocationRelativeTo(null);
        setContentPane(createContentPane());
        connectButton.addActionListener(event -> connectToServer());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                fileMenuBar.confirmSaveBeforeExit(() -> {
                    if (socketClient != null) {
                        socketClient.close();
                    }
                    MainFrame.this.dispose();
                });
            }
        });
    }

    private void markUnsaved() {
        fileMenuBar.markUnsaved();
    }

    private JPanel createContentPane() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 22));
        root.add(createHeaderPanel(), BorderLayout.NORTH);
        root.add(queryPanel, BorderLayout.CENTER);
        return root;
    }

    private JPanel createHeaderPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 10));
        panel.add(createTitlePanel(), BorderLayout.NORTH);
        panel.add(createConnectionPanel(), BorderLayout.CENTER);
        panel.add(createStatusPanel(), BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createTitlePanel() {
        JPanel panel = new JPanel(new BorderLayout());
        JLabel title = new JLabel("海洋鱼类信息管理系统");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 23f));
        title.setForeground(new java.awt.Color(24, 78, 119));
        JLabel subtitle = new JLabel("客户端连接、鱼类资料查询、增删改与文件管理");
        subtitle.setForeground(new java.awt.Color(95, 99, 104));
        panel.add(title, BorderLayout.NORTH);
        panel.add(subtitle, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createConnectionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new java.awt.Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(14, 20, 14, 20)));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(6, 10, 6, 10);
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
        JPanel panel = new JPanel(new GridLayout(1, 4, 12, 0));
        panel.add(createStatusCard("连接状态", connectionStatusLabel));
        panel.add(createStatusCard("服务器名称", serverNameLabel));
        panel.add(createStatusCard("服务器版本", serverVersionLabel));
        panel.add(createStatusCard("文件状态", fileStatusLabel));
        return panel;
    }

    private JPanel createStatusCard(String title, JLabel valueLabel) {
        JPanel card = new JPanel(new BorderLayout(5, 5));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new java.awt.Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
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
            SwingUtilities.invokeLater(() -> applyConnectionResult(candidate, finalResult));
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
            queryPanel.setConnected(true);
            DialogUtil.showConnectionSuccess(this);
            return;
        }

        candidate.close();
        connectionStatusLabel.setText("未连接");
        connectionStatusLabel.setForeground(null);
        serverNameLabel.setText("-");
        serverVersionLabel.setText("-");
        connectButton.setEnabled(true);
        queryPanel.setConnected(false);
        if (result.failureType() == SocketClient.FailureType.SERVER_UNAVAILABLE) {
            DialogUtil.showServerUnavailable(this);
        } else if (result.failureType() == SocketClient.FailureType.SERVER_ERROR) {
            DialogUtil.showServerError(this, result.message());
        } else {
            DialogUtil.showConnectionFailed(this, result.message());
        }
    }

    private SocketClient getSocketClient() {
        return socketClient;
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

    public FishQueryPanel getQueryPanel() {
        return queryPanel;
    }

    public FileMenuBar getFileMenuBar() {
        return fileMenuBar;
    }

    public JLabel getFileStatusLabel() {
        return fileStatusLabel;
    }
}
