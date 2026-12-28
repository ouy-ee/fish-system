package com.fish.client.ui;

import com.fish.client.model.FishDetail;
import com.fish.client.network.ServerMessageListener;
import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.menu.FileMenuBar;
import com.fish.client.ui.panel.AnnotationPanel;
import com.fish.client.ui.panel.ChatPanel;
import com.fish.client.ui.panel.ComparePanel;
import com.fish.client.ui.panel.FishDetailPanel;
import com.fish.client.ui.panel.FishQueryPanel;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import java.util.List;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 客户端主界面：上方为连接控制区，中部以标签页组织鱼类列表/聊天/详情/批注/对比，顶部为文件管理菜单。
 *
 * <p>连接成功后注册服务器消息监听器以接收聊天广播与断线通知；刷新按钮通过后台线程发送
 * REFRESH 获取服务器最新完整数据，并在 EDT 更新表格与对比下拉框。</p>
 */
public class MainFrame extends JFrame {

    private final JTextField nicknameField = new JTextField(20);
    private final JButton connectButton = new JButton("连接服务器");
    private final JButton refreshButton = new JButton("刷新");
    private final JLabel connectionStatusLabel = new JLabel("未连接");
    private final JLabel serverNameLabel = new JLabel("-");
    private final JLabel serverVersionLabel = new JLabel("-");
    private final JLabel fileStatusLabel = new JLabel(FileMenuBar.FileState.SAVED.label());

    private final FishQueryPanel queryPanel = new FishQueryPanel(this::getSocketClient, this::markUnsaved);
    private final ChatPanel chatPanel = new ChatPanel(this::getSocketClient, this::getConnectedNickname);
    private final FishDetailPanel detailPanel = new FishDetailPanel();
    private final AnnotationPanel annotationPanel =
            new AnnotationPanel(this::getSocketClient, this::getConnectedNickname);
    private final ComparePanel comparePanel = new ComparePanel(this::getSocketClient);
    private final JTabbedPane tabbedPane = new JTabbedPane();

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

    private final ServerMessageListener chatListener = chatPanel.createMessageListener();
    private final ServerMessageListener connectionListener = new ServerMessageListener() {
        @Override
        public void onConnectionLost(String reason) {
            SwingUtilities.invokeLater(() -> {
                markDisconnected();
                DialogUtil.showConnectionFailed(MainFrame.this,
                        reason == null || reason.isBlank() ? "与服务器的连接已断开" : reason);
            });
        }
    };

    private transient SocketClient socketClient;
    /** CONNECT 登记的昵称，聊天与批注以此为准，避免昵称输入框事后修改造成身份不一致。 */
    private volatile String connectedNickname = "";

    public MainFrame() {
        super("海洋鱼类信息管理系统");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setJMenuBar(fileMenuBar);
        setSize(1020, 760);
        setMinimumSize(new Dimension(900, 660));
        setLocationRelativeTo(null);
        setContentPane(createContentPane());
        addTabs();
        connectButton.addActionListener(event -> connectToServer());
        refreshButton.addActionListener(event -> refreshFromServer());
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

        // 选中行联动详情、GET_DETAIL 图片与批注；表格数据变化同步对比下拉框与详情
        queryPanel.setOnSelectionChange(this::handleSelectionChange);
        queryPanel.setOnDataChange(() -> {
            comparePanel.setFishList(queryPanel.getTableModel().getFishList());
            handleSelectionChange(queryPanel.getSelectedFish());
        });
        detailPanel.setOnOpenAnnotation(fish -> {
            annotationPanel.setFish(fish);
            tabbedPane.setSelectedComponent(annotationPanel);
        });
        detailPanel.setOnAddToCompare(fish -> {
            comparePanel.selectFish(fish);
            tabbedPane.setSelectedComponent(comparePanel);
        });
    }

    private void markUnsaved() {
        fileMenuBar.markUnsaved();
    }

    /** 选中行变化时先展示当前行，再后台通过 GET_DETAIL 获取服务器受控图片路径。 */
    private void handleSelectionChange(Fish fish) {
        detailPanel.setFish(fish);
        annotationPanel.setFish(fish);
        loadFishDetail(fish);
    }

    private void loadFishDetail(Fish fish) {
        SocketClient client = socketClient;
        if (fish == null || fish.getId() == null || client == null || !client.isConnected()) {
            return;
        }
        String id = fish.getId().trim();
        if (id.isEmpty()) {
            return;
        }
        Thread worker = new Thread(() -> {
            FishDetail detail = null;
            try {
                detail = new ClientFishService(client).getDetail(id);
            } catch (ClientFishService.QueryException | RuntimeException ignored) {
                // 详情获取失败时保留当前行基础字段展示，不影响其他界面
            }
            FishDetail finalDetail = detail;
            SwingUtilities.invokeLater(() -> {
                Fish current = detailPanel.getCurrentFish();
                if (current == null || !id.equals(current.getId())) {
                    return; // 用户已切换选中鱼类，丢弃过期详情
                }
                if (finalDetail != null) {
                    detailPanel.setDetail(finalDetail);
                }
            });
        }, "fish-detail-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private JPanel createContentPane() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));
        root.add(createHeaderPanel(), BorderLayout.NORTH);
        root.add(tabbedPane, BorderLayout.CENTER);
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
        JLabel subtitle = new JLabel("客户端连接、协作聊天、鱼类资料查询、增删改与文件管理");
        subtitle.setForeground(new java.awt.Color(95, 99, 104));
        panel.add(title, BorderLayout.NORTH);
        panel.add(subtitle, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createConnectionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new java.awt.Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));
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
        constraints.gridx = 3;
        panel.add(refreshButton, constraints);

        constraints.gridx = 0;
        constraints.gridy = 1;
        panel.add(new JLabel("服务端地址："), constraints);
        constraints.gridx = 1;
        constraints.gridwidth = 3;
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

    private void addTabs() {
        tabbedPane.addTab("鱼类列表", queryPanel);
        tabbedPane.addTab("聊天", chatPanel);
        tabbedPane.addTab("鱼类详情", detailPanel);
        tabbedPane.addTab("鱼类批注", annotationPanel);
        tabbedPane.addTab("鱼类对比", comparePanel);
    }

    private JComponent createStatusCard(String title, JLabel valueLabel) {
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
            detachListeners();
            if (socketClient != null) {
                socketClient.close();
            }
            socketClient = candidate;
            connectedNickname = nicknameField.getText().trim();
            socketClient.addMessageListener(connectionListener);
            socketClient.addMessageListener(chatListener);
            connectionStatusLabel.setText("已连接");
            connectionStatusLabel.setForeground(new java.awt.Color(28, 126, 74));
            serverNameLabel.setText(result.serverName());
            serverVersionLabel.setText(result.serverVersion());
            connectButton.setText("重新连接");
            connectButton.setEnabled(true);
            queryPanel.setConnected(true);
            chatPanel.setConnected(true, getConnectedNickname());
            annotationPanel.setConnected(true);
            DialogUtil.showConnectionSuccess(this);
            return;
        }

        candidate.close();
        connectionStatusLabel.setText("未连接");
        connectionStatusLabel.setForeground(null);
        serverNameLabel.setText("-");
        serverVersionLabel.setText("-");
        connectButton.setEnabled(true);
        connectedNickname = "";
        queryPanel.setConnected(false);
        chatPanel.setConnected(false, "");
        annotationPanel.setConnected(false);
        if (result.failureType() == SocketClient.FailureType.SERVER_UNAVAILABLE) {
            DialogUtil.showServerUnavailable(this);
        } else if (result.failureType() == SocketClient.FailureType.SERVER_ERROR) {
            DialogUtil.showServerError(this, result.message());
        } else {
            DialogUtil.showConnectionFailed(this, result.message());
        }
    }

    private void detachListeners() {
        if (socketClient != null) {
            socketClient.removeMessageListener(connectionListener);
            socketClient.removeMessageListener(chatListener);
        }
    }

    /** 被动断线时由 EDT 调用，重置连接状态与相关面板。 */
    private void markDisconnected() {
        connectionStatusLabel.setText("未连接");
        connectionStatusLabel.setForeground(null);
        serverNameLabel.setText("-");
        serverVersionLabel.setText("-");
        connectButton.setText("连接服务器");
        connectButton.setEnabled(true);
        connectedNickname = "";
        queryPanel.setConnected(false);
        chatPanel.setConnected(false, "");
        annotationPanel.setConnected(false);
    }

    /** 后台发送 REFRESH 获取服务器最新完整数据并在 EDT 更新表格。 */
    private void refreshFromServer() {
        SocketClient client = socketClient;
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(this);
            return;
        }
        refreshButton.setEnabled(false);
        Thread refreshThread = new Thread(() -> {
            List<Fish> latest = null;
            String error = null;
            try {
                latest = new ClientFishService(client).refresh();
            } catch (ClientFishService.QueryException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "刷新失败，请稍后重试";
            }
            List<Fish> finalLatest = latest;
            String finalError = error;
            SwingUtilities.invokeLater(() -> {
                refreshButton.setEnabled(true);
                if (finalError != null) {
                    queryPanel.getListPanel().setStatus("刷新失败：" + finalError, new Color(186, 48, 48));
                    DialogUtil.showOperationFailed(MainFrame.this, finalError);
                } else {
                    queryPanel.getListPanel().setData(finalLatest);
                    queryPanel.getListPanel().setStatus("刷新成功", new Color(28, 126, 74));
                }
            });
        }, "fish-refresh-thread");
        refreshThread.setDaemon(true);
        refreshThread.start();
    }

    private SocketClient getSocketClient() {
        return socketClient;
    }

    private String getConnectedNickname() {
        return connectedNickname;
    }

    private String getNickname() {
        return nicknameField.getText().trim();
    }

    public JTextField getNicknameField() {
        return nicknameField;
    }

    public JButton getConnectButton() {
        return connectButton;
    }

    public JButton getRefreshButton() {
        return refreshButton;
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

    public ChatPanel getChatPanel() {
        return chatPanel;
    }

    public FishDetailPanel getDetailPanel() {
        return detailPanel;
    }

    public AnnotationPanel getAnnotationPanel() {
        return annotationPanel;
    }

    public ComparePanel getComparePanel() {
        return comparePanel;
    }

    public JTabbedPane getTabbedPane() {
        return tabbedPane;
    }

    public FileMenuBar getFileMenuBar() {
        return fileMenuBar;
    }

    public JLabel getFileStatusLabel() {
        return fileStatusLabel;
    }
}
