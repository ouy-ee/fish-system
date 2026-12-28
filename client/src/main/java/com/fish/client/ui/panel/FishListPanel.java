package com.fish.client.ui.panel;

import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.model.FishTableModel;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 鱼类结果列表面板：结果数量、状态提示、新增/修改/删除/查看详情按钮与结果表格。
 *
 * <p>本面板承载从 QUERY 阶段的结果展示、CRUD 阶段的增删改，到第四阶段文件操作后
 * 列表刷新（{@link #setData(List)} / {@link #clearData()}）与未保存状态回调
 * （{@code onUnsavedChange}）相关的全部内容；查询条件由 {@link FishQueryPanel} 负责。</p>
 *
 * <p>增删改都在后台线程执行，界面更新统一通过 SwingUtilities.invokeLater 回到 EDT；
 * 操作成功后按当前查询条件重新执行 QUERY 刷新列表，并触发选择框选项刷新。</p>
 */
public class FishListPanel extends JPanel {

    private static final String[] DEFAULT_CONDITION = {"", "", "", "", "ASC"};
    private static final String CARD_TABLE = "table";
    private static final String CARD_EMPTY = "empty";

    private final Supplier<SocketClient> socketClientSupplier;
    private final Supplier<String[]> conditionSupplier;
    private final Runnable onUnsavedChange;
    private final Consumer<Boolean> onBusyChange;
    private final Runnable onOptionsRefresh;
    private Supplier<List<Fish>> allFishSupplier = java.util.Collections::emptyList;
    private Supplier<String> sessionIdSupplier = () -> "";
    private Predicate<String> permissionPredicate = permission -> true;
    private Consumer<Fish> onSelectionChange;
    private Consumer<Fish> onOpenDetail;
    private Runnable onDataChange = () -> {};
    private final FishTableModel tableModel = new FishTableModel();
    private final JTable table = new JTable(tableModel);
    private final CardLayout tableCards = new CardLayout();
    private final JPanel tableCardsPanel = new JPanel();

    private final JButton addButton = UIStyle.primaryButton("新增");
    private final JButton updateButton = UIStyle.secondaryButton("修改");
    private final JButton deleteButton = UIStyle.dangerButton("删除");
    private final JButton detailButton = UIStyle.secondaryButton("查看详情");

    private final JLabel resultCountLabel = new JLabel("查询结果：共 0 条");
    private final JLabel statusLabel = new JLabel("请先连接服务器");

    private boolean connected;
    private boolean busy; // 增删改进行中
    private boolean externalBusy; // 外部（查询/文件操作）进行中

    public FishListPanel(Supplier<SocketClient> socketClientSupplier) {
        this(socketClientSupplier, () -> DEFAULT_CONDITION.clone(), () -> {}, busy -> {},
                () -> {}, java.util.Collections::emptyList);
    }

    public FishListPanel(Supplier<SocketClient> socketClientSupplier,
                         Supplier<String[]> conditionSupplier,
                         Runnable onUnsavedChange,
                         Consumer<Boolean> onBusyChange) {
        this(socketClientSupplier, conditionSupplier, onUnsavedChange, onBusyChange,
                () -> {}, java.util.Collections::emptyList);
    }

    public FishListPanel(Supplier<SocketClient> socketClientSupplier,
                         Supplier<String[]> conditionSupplier,
                         Runnable onUnsavedChange,
                         Consumer<Boolean> onBusyChange,
                         Runnable onOptionsRefresh,
                         Supplier<List<Fish>> allFishSupplier) {
        this.socketClientSupplier = socketClientSupplier;
        this.conditionSupplier = conditionSupplier == null
                ? () -> DEFAULT_CONDITION.clone() : conditionSupplier;
        this.onUnsavedChange = onUnsavedChange == null ? () -> {} : onUnsavedChange;
        this.onBusyChange = onBusyChange == null ? busy -> {} : onBusyChange;
        this.onOptionsRefresh = onOptionsRefresh == null ? () -> {} : onOptionsRefresh;
        this.allFishSupplier = allFishSupplier == null
                ? java.util.Collections::emptyList : allFishSupplier;
        setLayout(new BorderLayout(0, 0));
        setBackground(UIStyle.PAGE_BG);
        add(createListPanel(), BorderLayout.CENTER);

        addButton.addActionListener(event -> addFish());
        updateButton.addActionListener(event -> updateFish());
        deleteButton.addActionListener(event -> deleteFish());
        detailButton.addActionListener(event -> openDetail());
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && onSelectionChange != null) {
                onSelectionChange.accept(getSelectedFishOrNull());
            }
        });
        // 双击有效行打开详情弹窗
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) {
                    int viewRow = table.rowAtPoint(event.getPoint());
                    if (viewRow >= 0) {
                        table.setRowSelectionInterval(viewRow, viewRow);
                        openDetail();
                    }
                }
            }
        });
    }

    /** 设置选中行变化回调（供详情/批注/对比面板联动）。 */
    public void setOnSelectionChange(Consumer<Fish> onSelectionChange) {
        this.onSelectionChange = onSelectionChange;
    }

    /** 设置打开详情弹窗回调（由主界面接通）。 */
    public void setOnOpenDetail(Consumer<Fish> onOpenDetail) {
        this.onOpenDetail = onOpenDetail;
    }

    /** 设置 sessionId 提供者，增删改请求按权限协议携带会话编号。 */
    public void setSessionIdSupplier(Supplier<String> sessionIdSupplier) {
        this.sessionIdSupplier = sessionIdSupplier == null ? () -> "" : sessionIdSupplier;
    }

    /**
     * 设置权限判断函数，控制新增/修改/删除按钮的可用状态。
     * 仅改善体验，真正的权限由服务器校验。
     */
    public void setPermissionPredicate(Predicate<String> permissionPredicate) {
        this.permissionPredicate = permissionPredicate == null
                ? permission -> true : permissionPredicate;
        updateButtonsEnabled();
    }

    /** 获取当前选中的鱼类资料，未选中返回 null（不弹提示）。 */
    public Fish getSelectedFishOrNull() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        return tableModel.getFishAt(table.convertRowIndexToModel(viewRow));
    }

    private JPanel createListPanel() {
        JPanel panel = UIStyle.card(new BorderLayout(0, 12), 14, 16, 14, 16);
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);

        resultCountLabel.setFont(UIStyle.boldFont(15));
        resultCountLabel.setForeground(UIStyle.TEXT);
        statusLabel.setFont(UIStyle.font(12, Font.PLAIN));
        statusLabel.setForeground(UIStyle.TEXT_SECONDARY);

        JPanel summary = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        summary.setOpaque(false);
        summary.add(resultCountLabel);
        summary.add(statusLabel);

        JPanel operationPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        operationPanel.setOpaque(false);
        operationPanel.add(addButton);
        operationPanel.add(updateButton);
        operationPanel.add(deleteButton);
        operationPanel.add(detailButton);

        header.add(summary, BorderLayout.WEST);
        header.add(operationPanel, BorderLayout.EAST);
        panel.add(header, BorderLayout.NORTH);

        UIStyle.styleTable(table);
        table.setAutoCreateRowSorter(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(76);
        table.getColumnModel().getColumn(1).setPreferredWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(190);
        table.getColumnModel().getColumn(3).setPreferredWidth(100);
        table.getColumnModel().getColumn(4).setPreferredWidth(80);
        table.getColumnModel().getColumn(5).setPreferredWidth(100);
        // 不再设置单元格悬浮提示，长内容可通过“查看详情”弹窗阅读
        table.setDefaultRenderer(Object.class, new FishRowRenderer());

        tableCardsPanel.setLayout(tableCards);
        tableCardsPanel.setOpaque(false);
        JScrollPane scroll = new JScrollPane(table);
        UIStyle.styleScrollPane(scroll);
        tableCardsPanel.add(scroll, CARD_TABLE);
        tableCardsPanel.add(createEmptyStatePanel(), CARD_EMPTY);
        tableCards.show(tableCardsPanel, CARD_EMPTY);
        panel.add(tableCardsPanel, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createEmptyStatePanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("暂无可展示的鱼类资料");
        title.setFont(UIStyle.boldFont(16));
        title.setForeground(UIStyle.TEXT);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel label = new JLabel("请调整查询条件或点击“查询”加载数据");
        label.setForeground(UIStyle.TEXT_SECONDARY);
        label.setFont(UIStyle.font(12, Font.PLAIN));
        label.setAlignmentX(Component.CENTER_ALIGNMENT);

        box.add(title);
        box.add(Box.createVerticalStrut(6));
        box.add(label);
        panel.add(box);
        return panel;
    }

    /** 鱼类行渲染器：沿用隔行底色与垂直居中，空体长“未知”以次要色区分。 */
    private static class FishRowRenderer extends javax.swing.table.DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            Component component = super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            String text = value == null ? "" : value.toString();
            setVerticalAlignment(SwingConstants.CENTER);
            setBorder(BorderFactory.createEmptyBorder(2, 10, 2, 10));
            if (!isSelected) {
                setBackground(row % 2 == 0 ? UIStyle.CARD_BG : UIStyle.TABLE_STRIPE_BG);
                // 空体长“未知”以次要色区分，不出现 "null" 等异常文本
                setForeground(com.fish.client.ui.model.FishTableModel.UNKNOWN_LENGTH.equals(text)
                        ? UIStyle.TEXT_SECONDARY : UIStyle.TEXT);
            }
            return component;
        }
    }

    /** 连接状态变化时更新提示；各按钮保持可点击以便提示“请先连接服务器”。 */
    public void setConnected(boolean connected) {
        this.connected = connected;
        if (busy || externalBusy) {
            return; // 请求进行中不覆盖当前状态
        }
        statusLabel.setText(connected ? "已连接，可以查询" : "请先连接服务器");
        statusLabel.setForeground(connected ? UIStyle.SUCCESS : null);
    }

    /** 设置查询/文件操作进行中状态，禁用增删改按钮以避免并发操作。 */
    public void setExternalBusy(boolean externalBusy) {
        this.externalBusy = externalBusy;
        updateButtonsEnabled();
    }

    /** 统一控制增删改按钮的可用状态，并通知外层同步查询按钮。 */
    private void setBusy(boolean busy) {
        this.busy = busy;
        updateButtonsEnabled();
        onBusyChange.accept(busy);
    }

    private void updateButtonsEnabled() {
        boolean enabled = !busy && !externalBusy;
        addButton.setEnabled(enabled && permissionPredicate.test("ADD"));
        updateButton.setEnabled(enabled && permissionPredicate.test("UPDATE"));
        deleteButton.setEnabled(enabled && permissionPredicate.test("DELETE"));
        detailButton.setEnabled(enabled);
    }

    /** 设置表格数据变化回调（例如同步鱼类对比下拉框）。 */
    public void setOnDataChange(Runnable onDataChange) {
        this.onDataChange = onDataChange == null ? () -> {} : onDataChange;
    }

    /** 更新表格数据与结果数量（QUERY 或文件操作刷新后调用）。 */
    public void setData(List<Fish> fishList) {
        tableModel.setFishList(fishList);
        resultCountLabel.setText("查询结果：共 " + tableModel.getFishList().size() + " 条");
        showTableCard(!tableModel.getFishList().isEmpty());
        onDataChange.run();
    }

    /** 清空表格数据与结果数量。 */
    public void clearData() {
        tableModel.setFishList(null);
        resultCountLabel.setText("查询结果：共 0 条");
        statusLabel.setText(connected ? "已清空条件" : "请先连接服务器");
        statusLabel.setForeground(null);
        showTableCard(false);
        onDataChange.run();
    }

    private void showTableCard(boolean hasData) {
        tableCards.show(tableCardsPanel, hasData ? CARD_TABLE : CARD_EMPTY);
    }

    /** 设置状态提示文本与颜色。 */
    public void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }

    /** 当前表格中的鱼类资料（供第四阶段“导出当前结果”使用）。 */
    public List<Fish> getFishList() {
        return tableModel.getFishList();
    }

    private SocketClient requireConnectedClient() {
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(this);
            statusLabel.setText("请先连接服务器");
            statusLabel.setForeground(null);
            return null;
        }
        return client;
    }

    /** 获取当前选中的鱼类资料，未选中时提示并返回 null。 */
    private Fish requireSelectedFish(String action) {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            DialogUtil.showSelectRecordFirst(this, action);
            return null;
        }
        int modelRow = table.convertRowIndexToModel(viewRow);
        Fish fish = tableModel.getFishAt(modelRow);
        if (fish == null) {
            DialogUtil.showSelectRecordFirst(this, action);
        }
        return fish;
    }

    /** 打开详情弹窗：未选中提示，否则交由主界面回调展示。 */
    private void openDetail() {
        if (requireConnectedClient() == null) {
            return;
        }
        Fish selected = requireSelectedFish("查看");
        if (selected == null || onOpenDetail == null) {
            return;
        }
        onOpenDetail.accept(selected);
    }

    /** 新增鱼类：打开表单（含完整工作数据的所属科/生境选项）-> 后台发送 ADD -> 成功后重新 QUERY。 */
    private void addFish() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        Fish input = FishEditPanel.showDialog(this, null, allFishSupplier.get());
        if (input == null) {
            return; // 用户取消
        }
        runMutation(client, "新增", service -> {
            service.addFish(input);
            return "新增成功";
        });
    }

    /** 修改鱼类：加载选中行 -> 打开表单 -> 后台发送 UPDATE -> 成功后重新 QUERY 刷新。 */
    private void updateFish() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        Fish selected = requireSelectedFish("修改");
        if (selected == null) {
            return;
        }
        Fish input = FishEditPanel.showDialog(this, selected, allFishSupplier.get());
        if (input == null) {
            return; // 用户取消，不发送 UPDATE
        }
        runMutation(client, "修改", service -> {
            service.updateFish(input);
            return "修改成功";
        });
    }

    /** 删除鱼类：二次确认 -> 后台发送 DELETE -> 成功后重新 QUERY 刷新。 */
    private void deleteFish() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        Fish selected = requireSelectedFish("删除");
        if (selected == null) {
            return;
        }
        if (!DialogUtil.showDeleteConfirm(this, selected.getId(), selected.getNameCn())) {
            return; // 用户取消，不发送 DELETE
        }
        String id = selected.getId();
        runMutation(client, "删除", service -> {
            service.deleteFish(id);
            return "删除成功";
        });
    }

    /**
     * 在后台线程执行增删改，成功后按当前条件重新 QUERY，最后统一 invokeLater 更新界面。
     */
    private void runMutation(SocketClient client, String action, MutationTask task) {
        String[] condition = conditionSupplier.get();
        ClientFishService service = new ClientFishService(client, sessionIdSupplier);
        setBusy(true);
        statusLabel.setText(action + "中...");
        statusLabel.setForeground(UIStyle.PRIMARY);

        Thread mutationThread = new Thread(() -> {
            String error = null;
            String successMessage = null;
            List<Fish> refreshed = null;
            String refreshError = null;
            try {
                successMessage = task.execute(service);
                refreshed = service.query(
                        condition[0], condition[1], condition[2], condition[3], condition[4]);
            } catch (ClientFishService.CrudException e) {
                error = DialogUtil.crudErrorMessage(e.getCode(), e.getMessage());
            } catch (ClientFishService.QueryException e) {
                refreshError = "操作成功，但刷新列表失败：" + e.getMessage();
            } catch (RuntimeException e) {
                if (successMessage == null) {
                    error = action + "失败，请稍后重试";
                } else {
                    refreshError = "操作成功，但刷新列表失败";
                }
            }
            String finalError = error;
            String finalSuccess = successMessage;
            List<Fish> finalRefreshed = refreshed;
            String finalRefreshError = refreshError;
            SwingUtilities.invokeLater(() -> applyMutationResult(
                    action, finalError, finalSuccess, finalRefreshed, finalRefreshError));
        }, "fish-mutation-thread");
        mutationThread.setDaemon(true);
        mutationThread.start();
    }

    private void applyMutationResult(String action, String error, String successMessage,
                                     List<Fish> refreshed, String refreshError) {
        if (error != null) {
            statusLabel.setText(action + "失败：" + error);
            statusLabel.setForeground(UIStyle.DANGER);
            DialogUtil.showOperationFailed(this, error);
        } else {
            onUnsavedChange.run(); // CRUD 成功后标记未保存状态
            onOptionsRefresh.run(); // 刷新所属科/生境选择框选项
            if (refreshed != null) {
                setData(refreshed);
            }
            if (refreshError != null) {
                statusLabel.setText(refreshError);
                statusLabel.setForeground(UIStyle.DANGER);
                DialogUtil.showOperationFailed(this, refreshError);
            } else {
                statusLabel.setText(action + "成功");
                statusLabel.setForeground(UIStyle.SUCCESS);
                DialogUtil.showOperationSuccess(this, successMessage);
            }
        }
        setBusy(false);
    }

    @FunctionalInterface
    private interface MutationTask {
        String execute(ClientFishService service) throws ClientFishService.CrudException;
    }

    public FishTableModel getTableModel() {
        return tableModel;
    }

    public JTable getTable() {
        return table;
    }

    public JButton getAddButton() {
        return addButton;
    }

    public JButton getUpdateButton() {
        return updateButton;
    }

    public JButton getDeleteButton() {
        return deleteButton;
    }

    public JButton getDetailButton() {
        return detailButton;
    }

    public JLabel getResultCountLabel() {
        return resultCountLabel;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }
}
