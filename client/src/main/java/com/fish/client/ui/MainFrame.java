package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.model.FishDetail;
import com.fish.client.network.ServerMessageListener;
import com.fish.client.network.SocketClient;
import com.fish.client.service.AuthClientService;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.menu.FileMenuBar;
import com.fish.client.ui.panel.AnnotationPanel;
import com.fish.client.ui.panel.ChatPanel;
import com.fish.client.ui.panel.ComparePanel;
import com.fish.client.ui.panel.FishDetailPanel;
import com.fish.client.ui.panel.FishQueryPanel;
import com.fish.client.util.DialogUtil;
import com.fish.client.util.PermissionViewUtil;
import com.fish.common.model.Fish;

import java.util.List;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 客户端主界面：顶部为用户信息与文件管理菜单，中部以标签页组织鱼类列表/聊天/详情/批注/对比，
 * 管理员额外显示服务器日志标签页。
 *
 * <p>连接与登录由 {@link LoginFrame} 完成后传入 {@link SessionContext} 与已连接的
 * {@link SocketClient}。需要权限的请求通过 sessionId 由服务器校验；界面按角色显示/禁用
 * 菜单和按钮仅用于改善体验，不能代替服务器端权限判断。</p>
 */
public class MainFrame extends JFrame {

    private final SessionContext session;
    private final SocketClient socketClient;
    private final String connectedNickname;

    private final JButton refreshButton = new JButton("刷新");
    private final JLabel connectionStatusLabel = new JLabel("已连接");
    private final JLabel serverNameLabel = new JLabel("-");
    private final JLabel serverVersionLabel = new JLabel("-");
    private final JLabel fileStatusLabel = new JLabel(FileMenuBar.FileState.SAVED.label());

    private final UserInfoPanel userInfoPanel;
    private final FishQueryPanel queryPanel;
    private final ChatPanel chatPanel;
    private final FishDetailPanel detailPanel = new FishDetailPanel();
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
        this.session = session == null ? new SessionContext() : session;
        this.socketClient = socketClient;
        this.connectedNickname = connectNickname == null || connectNickname.isBlank()
                ? this.session.getUsername() : connectNickname.trim();

        this.userInfoPanel = new UserInfoPanel(this.session, this::logout);
        this.queryPanel = new FishQueryPanel(this::getSocketClient, this::markUnsaved);
        this.queryPanel.setSessionIdSupplier(this.session::getSessionId);
        this.chatPanel = new ChatPanel(this::getSocketClient, this::getConnectedNickname);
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
                fileStatusLabel.setText(text == null ? "" : text);
            }

            @Override
            public void refreshAfterFileOperation() {
                queryPanel.refresh();
            }
        }, this.session::getSessionId);

        this.adminLogPanel = PermissionViewUtil.hasPermission(this.session, PermissionViewUtil.PERM_VIEW_LOGS)
                ? new AdminLogPanel(this::getSocketClient, this.session) : null;

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setJMenuBar(fileMenuBar);
        setSize(1020, 760);
        setMinimumSize(new Dimension(900, 660));
        setLocationRelativeTo(null);
        setContentPane(createContentPane());
        addTabs();
        applyPermissions();

        if (connectResult != null) {
            serverNameLabel.setText(connectResult.serverName());
            serverVersionLabel.setText(connectResult.serverVersion());
        }
        if (socketClient != null) {
            socketClient.addMessageListener(connectionListener);
            socketClient.addMessageListener(chatListener);
        }
        connectionStatusLabel.setText(socketClient != null && socketClient.isConnected() ? "已连接" : "未连接");
        connectionStatusLabel.setForeground(new Color(28, 126, 74));
        queryPanel.setConnected(true);
        chatPanel.setConnected(true, getConnectedNickname());
        annotationPanel.setConnected(true);

        refreshButton.addActionListener(event -> refreshFromServer());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                fileMenuBar.confirmSaveBeforeExit(() -> closeApplication());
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
                detail = new ClientFishService(client, session::getSessionId).getDetail(id);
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
        panel.add(createSessionPanel(), BorderLayout.CENTER);
        panel.add(createStatusPanel(), BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createTitlePanel() {
        JPanel panel = new JPanel(new BorderLayout());
        JLabel title = new JLabel("海洋鱼类信息管理系统");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 23f));
        title.setForeground(new Color(24, 78, 119));
        JLabel subtitle = new JLabel("角色权限、协作聊天、鱼类资料查询、增删改、文件管理与服务器日志");
        subtitle.setForeground(new Color(95, 99, 104));
        panel.add(title, BorderLayout.NORTH);
        panel.add(subtitle, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createSessionPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 6));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(10, 18, 10, 18)));
        panel.add(userInfoPanel, BorderLayout.CENTER);
        panel.add(refreshButton, BorderLayout.EAST);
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
        if (adminLogPanel != null) {
            tabbedPane.addTab("服务器日志", adminLogPanel);
        }
    }

    private JComponent createStatusCard(String title, JLabel valueLabel) {
        JPanel card = new JPanel(new BorderLayout(5, 5));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setForeground(new Color(95, 99, 104));
        valueLabel.setHorizontalAlignment(SwingConstants.LEFT);
        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD));
        card.add(titleLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    /** 退出登录：发送 LOGOUT，清除会话并返回登录窗口。 */
    private void logout() {
        userInfoPanel.getLogoutButton().setEnabled(false);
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
            List<Fish> latest = null;
            String error = null;
            try {
                latest = new ClientFishService(client, session::getSessionId).refresh();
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

    public SessionContext getSession() {
        return session;
    }

    public UserInfoPanel getUserInfoPanel() {
        return userInfoPanel;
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
