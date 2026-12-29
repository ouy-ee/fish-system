package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.network.ServerMessageListener;
import com.fish.client.network.SocketClient;
import com.fish.client.service.AuthClientService;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.menu.FileMenuBar;
import com.fish.client.ui.panel.AnnotationPanel;
import com.fish.client.ui.panel.ChatPanel;
import com.fish.client.ui.panel.ComparePanel;
import com.fish.client.ui.panel.FishQueryPanel;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.fish.client.util.PermissionViewUtil;
import com.fish.common.model.Fish;

import java.awt.event.KeyEvent;
import java.util.List;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 客户端主界面：顶部为用户信息与文件管理菜单，中部以标签页组织鱼类列表/聊天/批注/对比，
 * 管理员额外显示服务器日志标签页；鱼类详情改为双击或“查看详情”按钮打开的模态弹窗。
 *
 * <p>连接与登录由 {@link LoginFrame} 完成后传入 {@link SessionContext} 与已连接的
 * {@link SocketClient}。需要权限的请求通过 sessionId 由服务器校验；界面按角色显示/禁用
 * 菜单和按钮仅用于改善体验，不能代替服务器端权限判断。</p>
 */
public class MainFrame extends JFrame {

    private final SessionContext session;
    private final SocketClient socketClient;
    private final String connectedNickname;

    private final JButton refreshButton = UIStyle.lightButton("刷新");
    private final JButton logoutButton = UIStyle.lightButton("退出登录");
    private final JLabel connectionStatusLabel = new JLabel("已连接");
    private final JLabel serverAddressLabel = new JLabel(
            SocketClient.DEFAULT_HOST + ":" + SocketClient.DEFAULT_PORT);
    private final JLabel serverNameLabel = new JLabel("-");
    private final JLabel serverVersionLabel = new JLabel("-");
    private final JLabel fileStatusLabel = new JLabel(FileMenuBar.FileState.SAVED.label());

    private final UserInfoPanel userInfoPanel;
    private final FishQueryPanel queryPanel;
    private final ChatPanel chatPanel;
    private final AnnotationPanel annotationPanel;
    private final ComparePanel comparePanel;
    private final AdminLogPanel adminLogPanel;
    private final JTabbedPane tabbedPane = new JTabbedPane();

    private final FileMenuBar fileMenuBar;

    private final ServerMessageListener chatListener;
    private final ServerMessageListener connectionListener = new ServerMessageListener() {
        @Override
        public void onConnectionLost(String reason) {
            SwingUtilities.invokeLater(() -> {
                DialogUtil.showConnectionFailed(MainFrame.this,
                        reason == null || reason.isBlank() ? "与服务器的连接已断开，请重新登录" : reason);
                returnToLogin();
            });
        }
    };

    /** 主界面构造函数：由登录成功后传入会话、连接与 CONNECT 握手结果。 */
    public MainFrame(SessionContext session, SocketClient socketClient,
                     SocketClient.ConnectResult connectResult, String connectNickname) {
        super("海洋鱼类信息管理系统");
        UIStyle.installGlobalStyle();
        this.session = session == null ? new SessionContext() : session;
        this.socketClient = socketClient;
        this.connectedNickname = connectNickname == null || connectNickname.isBlank()
                ? this.session.getUsername() : connectNickname.trim();

        this.userInfoPanel = new UserInfoPanel(this.session, this::logout);
        this.queryPanel = new FishQueryPanel(this::getSocketClient, this::markUnsaved);
        this.queryPanel.setSessionIdSupplier(this.session::getSessionId);
        this.chatPanel = new ChatPanel(this::getSocketClient, this::getConnectedNickname);
        this.chatPanel.setSessionIdSupplier(this.session::getSessionId);
        this.annotationPanel = new AnnotationPanel(this::getSocketClient, this::getConnectedNickname);
        this.comparePanel = new ComparePanel(this::getSocketClient);
        this.chatListener = chatPanel.createMessageListener();

        this.fileMenuBar = new FileMenuBar(new FileMenuBar.Context() {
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
                updateFileStatusLabel(text);
            }

            @Override
            public void refreshAfterFileOperation() {
                queryPanel.refresh();
                queryPanel.refreshOptionsFromServer();
            }
        }, this.session::getSessionId);

        this.adminLogPanel = PermissionViewUtil.hasPermission(this.session, PermissionViewUtil.PERM_VIEW_LOGS)
                ? new AdminLogPanel(this::getSocketClient, this.session) : null;

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setJMenuBar(fileMenuBar);
        setSize(1100, 780);
        setMinimumSize(new Dimension(960, 680));
        setLocationRelativeTo(null);
        setContentPane(createContentPane());
        addTabs();
        applyPermissions();

        if (socketClient != null) {
            serverAddressLabel.setText(socketClient.getServerAddress());
        }
        if (connectResult != null) {
            serverNameLabel.setText(connectResult.serverName());
            serverVersionLabel.setText(connectResult.serverVersion());
        }
        if (socketClient != null) {
            socketClient.addMessageListener(connectionListener);
            socketClient.addMessageListener(chatListener);
        }
        boolean connected = socketClient != null && socketClient.isConnected();
        connectionStatusLabel.setText(connected ? "已连接" : "未连接");
        connectionStatusLabel.setForeground(connected ? UIStyle.SUCCESS : UIStyle.DANGER);
        queryPanel.setConnected(true);
        chatPanel.setConnected(true, getConnectedNickname());
        annotationPanel.setConnected(true);

        refreshButton.addActionListener(event -> refreshFromServer());
        logoutButton.addActionListener(event -> logout());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                fileMenuBar.confirmSaveBeforeExit(() -> closeApplication());
            }
        });

        // 选中行联动批注；表格数据变化同步对比下拉框
        queryPanel.setOnSelectionChange(this::handleSelectionChange);
        queryPanel.setOnDataChange(() -> {
            comparePanel.setFishList(queryPanel.getTableModel().getFishList());
            handleSelectionChange(queryPanel.getSelectedFish());
        });
        // 双击记录或“查看详情”按钮打开详情弹窗，弹窗内批注/对比入口跳转回对应标签
        queryPanel.setOnOpenDetail(this::openDetailDialog);

        installShortcuts();

        // 登录进入主界面后自动获取服务器最新数据
        SwingUtilities.invokeLater(this::refreshFromServer);
    }

    /** 兼容旧入口：不传握手信息时仅使用会话与连接构造主界面。 */
    public MainFrame(SessionContext session, SocketClient socketClient) {
        this(session, socketClient, null, null);
    }

    private void applyPermissions() {
        PermissionViewUtil.applyToFishListPanel(queryPanel.getListPanel(), session);
        PermissionViewUtil.applyToFileMenuBar(fileMenuBar, session);
    }

    private void markUnsaved() {
        fileMenuBar.markUnsaved();
    }

    /** 选中行变化时联动批注面板；详情展示已迁移到弹窗，不再常驻刷新。 */
    private void handleSelectionChange(Fish fish) {
        annotationPanel.setFish(fish);
    }

    /** 打开鱼类详情弹窗，内部异步请求 GET_DETAIL 并校验可见性与 id 一致性。 */
    private void openDetailDialog(Fish fish) {
        if (fish == null) {
            return;
        }
        FishDetailDialog.showDialog(this, fish, this::getSocketClient, session::getSessionId,
                selected -> {
                    annotationPanel.setFish(selected);
                    tabbedPane.setSelectedComponent(annotationPanel);
                },
                selected -> {
                    comparePanel.selectFish(selected);
                    tabbedPane.setSelectedComponent(comparePanel);
                });
    }

    /** 常用快捷键：F5/Ctrl+R 刷新服务器数据、Ctrl+S 保存（ADMIN）。 */
    private void installShortcuts() {
        KeyStroke refreshKey = KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0);
        getRootPane().registerKeyboardAction(event -> refreshFromServer(),
                refreshKey, JComponent.WHEN_IN_FOCUSED_WINDOW);
        KeyStroke ctrlR = KeyStroke.getKeyStroke(KeyEvent.VK_R,
                Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
        getRootPane().registerKeyboardAction(event -> refreshFromServer(),
                ctrlR, JComponent.WHEN_IN_FOCUSED_WINDOW);
        KeyStroke ctrlS = KeyStroke.getKeyStroke(KeyEvent.VK_S,
                Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
        getRootPane().registerKeyboardAction(event -> {
            if (PermissionViewUtil.hasPermission(session, PermissionViewUtil.PERM_SAVE)) {
                fileMenuBar.triggerSave();
            }
        }, ctrlS, JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private JPanel createContentPane() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UIStyle.PAGE_BG);
        root.add(createHeaderPanel(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(UIStyle.PAGE_BG);
        body.setBorder(BorderFactory.createEmptyBorder(16, 20, 18, 20));
        body.add(tabbedPane, BorderLayout.CENTER);
        root.add(body, BorderLayout.CENTER);
        return root;
    }

    private JPanel createHeaderPanel() {
        HeroPanel panel = new HeroPanel();
        panel.setLayout(new BorderLayout(0, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 24, 15, 24));
        panel.add(createToolbarPanel(), BorderLayout.NORTH);
        panel.add(createStatusPanel(), BorderLayout.CENTER);
        return panel;
    }

    /** 浅色顶栏：左侧系统标题，右侧会话信息与同级别的退出登录、刷新按钮。 */
    private JPanel createToolbarPanel() {
        JPanel panel = new JPanel(new BorderLayout(18, 0));
        panel.setOpaque(false);

        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 3));
        titles.setOpaque(false);
        JLabel title = new JLabel("海洋鱼类信息管理系统");
        title.setFont(UIStyle.boldFont(UIStyle.FONT_SIZE_TITLE + 1));
        title.setForeground(UIStyle.TEXT);
        JLabel subtitle = new JLabel("海洋生物资料管理  ·  团队协作  ·  文件管理");
        subtitle.setFont(UIStyle.font(12, Font.PLAIN));
        subtitle.setForeground(UIStyle.TEXT_SECONDARY);
        titles.add(title);
        titles.add(subtitle);
        panel.add(titles, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        logoutButton.setPreferredSize(new Dimension(100, 36));
        refreshButton.setPreferredSize(new Dimension(96, 36));
        actions.add(userInfoPanel);
        actions.add(logoutButton);
        actions.add(refreshButton);
        panel.add(actions, BorderLayout.EAST);
        return panel;
    }

    private JPanel createStatusPanel() {
        JPanel panel = new JPanel(new GridLayout(1, 5, 12, 0));
        panel.setOpaque(false);
        panel.add(createStatusCard("连接状态", UIStyle.SUCCESS, connectionStatusLabel));
        panel.add(createStatusCard("服务器地址", UIStyle.ACCENT, serverAddressLabel));
        panel.add(createStatusCard("服务器名称", UIStyle.ACCENT, serverNameLabel));
        panel.add(createStatusCard("服务器版本", UIStyle.TEXT_SECONDARY, serverVersionLabel));
        panel.add(createStatusCard("文件状态", UIStyle.WARNING, fileStatusLabel));
        updateFileStatusLabel(fileStatusLabel.getText());
        return panel;
    }

    private void addTabs() {
        tabbedPane.addTab("鱼类列表", queryPanel);
        tabbedPane.addTab("聊天", chatPanel);
        tabbedPane.addTab("鱼类批注", annotationPanel);
        tabbedPane.addTab("鱼类对比", comparePanel);
        if (adminLogPanel != null) {
            tabbedPane.addTab("服务器日志", adminLogPanel);
        }
        UIStyle.styleTabbedPane(tabbedPane);
    }

    private JComponent createStatusCard(String title, Color dotColor, JLabel valueLabel) {
        JPanel card = UIStyle.card(new BorderLayout(0, 5), 8, 13, 8, 13);
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        titleRow.setOpaque(false);
        titleRow.add(UIStyle.statusDot(dotColor));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(UIStyle.font(11, Font.PLAIN));
        titleLabel.setForeground(UIStyle.TEXT_SECONDARY);
        titleRow.add(titleLabel);
        valueLabel.setHorizontalAlignment(SwingConstants.LEFT);
        valueLabel.setFont(UIStyle.boldFont(UIStyle.FONT_SIZE_BODY));
        valueLabel.setForeground(UIStyle.TEXT);
        card.add(titleRow, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    /** 文件状态是主界面实时变化的文本：根据“失败 / 超时 / 未保存 / 处理中 / 已保存 / 成功”切换语义色。 */
    private void updateFileStatusLabel(String text) {
        String status = text == null ? "" : text;
        fileStatusLabel.setText(status);
        if (status.contains("失败")) {
            fileStatusLabel.setForeground(UIStyle.DANGER);
        } else if (status.contains("超时") || status.contains("未保存")) {
            fileStatusLabel.setForeground(UIStyle.WARNING);
        } else if (status.contains("保存中") || status.contains("处理中")
                || status.contains("中...")) {
            fileStatusLabel.setForeground(UIStyle.ACCENT);
        } else if (status.contains("已保存") || status.contains("成功")) {
            fileStatusLabel.setForeground(UIStyle.SUCCESS);
        } else {
            fileStatusLabel.setForeground(UIStyle.TEXT);
        }
    }

    /** 顶部浅色纯色区域：与文件菜单栏保持一致的简洁背景。 */
    private static class HeroPanel extends JPanel {
        HeroPanel() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(UIStyle.HERO_LIGHT);
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(UIStyle.BORDER);
                g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /** 退出登录：发送 LOGOUT，清除会话并返回登录窗口。 */
    private void logout() {
        logoutButton.setEnabled(false);
        String sessionId = session.getSessionId();
        SocketClient client = socketClient;
        Thread worker = new Thread(() -> {
            String error = null;
            try {
                if (client != null && client.isConnected() && !sessionId.isEmpty()) {
                    new AuthClientService(client).logout(sessionId);
                }
            } catch (AuthClientService.AuthException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "退出登录失败";
            }
            final String finalError = error;
            SwingUtilities.invokeLater(() -> {
                if (finalError != null && !finalError.isBlank()) {
                    DialogUtil.showOperationFailed(MainFrame.this, finalError);
                }
                returnToLogin();
            });
        }, "fish-logout-thread");
        worker.setDaemon(true);
        worker.start();
    }

    /** 清除本地会话、断开连接并返回登录窗口。 */
    private void returnToLogin() {
        detachListeners();
        session.clear();
        if (socketClient != null) {
            socketClient.close();
        }
        dispose();
        LoginFrame loginFrame = new LoginFrame();
        loginFrame.setVisible(true);
    }

    /** 关闭程序前尽量发送 LOGOUT，避免残留无效会话。 */
    private void closeApplication() {
        String sessionId = session.getSessionId();
        SocketClient client = socketClient;
        Thread worker = new Thread(() -> {
            try {
                if (client != null && client.isConnected() && !sessionId.isEmpty()) {
                    new AuthClientService(client).logout(sessionId);
                }
            } catch (Exception ignored) {
                // 退出阶段不阻塞用户关闭窗口
            } finally {
                if (client != null) {
                    client.close();
                }
                SwingUtilities.invokeLater(() -> {
                    dispose();
                    System.exit(0);
                });
            }
        }, "fish-exit-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private void detachListeners() {
        if (socketClient != null) {
            socketClient.removeMessageListener(connectionListener);
            socketClient.removeMessageListener(chatListener);
        }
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
            ClientFishService.RefreshResult refreshed = null;
            String error = null;
            try {
                refreshed = new ClientFishService(client, session::getSessionId).refreshDetailed();
            } catch (ClientFishService.QueryException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "刷新失败，请稍后重试";
            }
            ClientFishService.RefreshResult finalRefreshed = refreshed;
            String finalError = error;
            SwingUtilities.invokeLater(() -> {
                refreshButton.setEnabled(true);
                if (finalError != null) {
                    queryPanel.getListPanel().setStatus("刷新失败：" + finalError, UIStyle.DANGER);
                    DialogUtil.showOperationFailed(MainFrame.this, finalError);
                    return;
                }
                List<Fish> latest = finalRefreshed.fishList();
                queryPanel.getListPanel().setData(latest);
                String status = "刷新成功，当前共 " + latest.size() + " 条资料";
                String by = finalRefreshed.lastModifiedBy();
                String at = finalRefreshed.lastModifiedAt();
                if (!by.isEmpty() || !at.isEmpty()) {
                    status += "；最后修改：" + (by.isEmpty() ? "-" : by)
                            + (at.isEmpty() ? "" : "，" + at);
                }
                queryPanel.getListPanel().setStatus(status, UIStyle.SUCCESS);
                queryPanel.updateOptionsFromAllData(latest);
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

    public SessionContext getSession() {
        return session;
    }

    public UserInfoPanel getUserInfoPanel() {
        return userInfoPanel;
    }

    public JButton getRefreshButton() {
        return refreshButton;
    }

    public JButton getLogoutButton() {
        return logoutButton;
    }

    public JLabel getServerAddressLabel() {
        return serverAddressLabel;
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

    public AnnotationPanel getAnnotationPanel() {
        return annotationPanel;
    }

    public ComparePanel getComparePanel() {
        return comparePanel;
    }

    public AdminLogPanel getAdminLogPanel() {
        return adminLogPanel;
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
