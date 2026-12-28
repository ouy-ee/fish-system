package com.fish.client.ui.panel;

import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.model.FishTableModel;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 鱼类结果列表面板：结果数量、状态提示、新增/修改/删除按钮与结果表格。
 *
 * <p>本面板承载从 QUERY 阶段的结果展示、CRUD 阶段的增删改，到第四阶段文件操作后
 * 列表刷新（{@link #setData(List)} / {@link #clearData()}）与未保存状态回调
 * （{@code onUnsavedChange}）相关的全部内容；查询条件由 {@link FishQueryPanel} 负责。</p>
 *
 * <p>增删改都在后台线程执行，界面更新统一通过 SwingUtilities.invokeLater 回到 EDT；
 * 操作成功后按当前查询条件重新执行 QUERY 刷新列表。</p>
 */
public class FishListPanel extends JPanel {

    private static final String[] DEFAULT_CONDITION = {"", "", "", "", "ASC"};

    private final Supplier<SocketClient> socketClientSupplier;
    private final Supplier<String[]> conditionSupplier;
    private final Runnable onUnsavedChange;
    private final Consumer<Boolean> onBusyChange;
    private Supplier<String> sessionIdSupplier = () -> "";
    private Predicate<String> permissionPredicate = permission -> true;
    private Consumer<Fish> onSelectionChange;
    private Runnable onDataChange = () -> {};
    private final FishTableModel tableModel = new FishTableModel();
    private final JTable table = new JTable(tableModel);

    private final JButton addButton = new JButton("新增");
    private final JButton updateButton = new JButton("修改");
    private final JButton deleteButton = new JButton("删除");

    private final JLabel resultCountLabel = new JLabel("查询结果：共 0 条");
    private final JLabel statusLabel = new JLabel("请先连接服务器");

    private boolean connected;
    private boolean busy; // 增删改进行中
    private boolean externalBusy; // 外部（查询/文件操作）进行中

    public FishListPanel(Supplier<SocketClient> socketClientSupplier) {
        this(socketClientSupplier, () -> DEFAULT_CONDITION.clone(), () -> {}, busy -> {});
    }

    public FishListPanel(Supplier<SocketClient> socketClientSupplier,
                         Supplier<String[]> conditionSupplier,
                         Runnable onUnsavedChange,
                         Consumer<Boolean> onBusyChange) {
        this.socketClientSupplier = socketClientSupplier;
        this.conditionSupplier = conditionSupplier == null
                ? () -> DEFAULT_CONDITION.clone() : conditionSupplier;
        this.onUnsavedChange = onUnsavedChange == null ? () -> {} : onUnsavedChange;
        this.onBusyChange = onBusyChange == null ? busy -> {} : onBusyChange;
        setLayout(new BorderLayout(8, 8));
        add(createListPanel(), BorderLayout.CENTER);

        addButton.addActionListener(event -> addFish());
        updateButton.addActionListener(event -> updateFish());
        deleteButton.addActionListener(event -> deleteFish());
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && onSelectionChange != null) {
                onSelectionChange.accept(getSelectedFishOrNull());
            }
        });
    }

    /** 设置选中行变化回调（供详情/批注/对比面板联动）。 */
    public void setOnSelectionChange(Consumer<Fish> onSelectionChange) {
        this.onSelectionChange = onSelectionChange;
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
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel header = new JPanel(new BorderLayout());
        resultCountLabel.setFont(resultCountLabel.getFont().deriveFont(Font.BOLD));

        JPanel operationPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        operationPanel.add(addButton);
        operationPanel.add(updateButton);
        operationPanel.add(deleteButton);

        header.add(resultCountLabel, BorderLayout.WEST);
        header.add(operationPanel, BorderLayout.CENTER);
        header.add(statusLabel, BorderLayout.EAST);
        panel.add(header, BorderLayout.NORTH);

        table.setRowHeight(26);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(70);
        table.getColumnModel().getColumn(1).setPreferredWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(190);
        table.getColumnModel().getColumn(3).setPreferredWidth(100);
        table.getColumnModel().getColumn(4).setPreferredWidth(80);
        table.getColumnModel().getColumn(5).setPreferredWidth(100);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    /** 连接状态变化时更新提示；各按钮保持可点击以便提示“请先连接服务器”。 */
    public void setConnected(boolean connected) {
        this.connected = connected;
        if (busy || externalBusy) {
            return; // 请求进行中不覆盖当前状态
        }
        statusLabel.setText(connected ? "已连接，可以查询" : "请先连接服务器");
        statusLabel.setForeground(null);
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
    }

    /** 设置表格数据变化回调（例如同步鱼类对比下拉框）。 */
    public void setOnDataChange(Runnable onDataChange) {
        this.onDataChange = onDataChange == null ? () -> {} : onDataChange;
    }

    /** 更新表格数据与结果数量（QUERY 或文件操作刷新后调用）。 */
    public void setData(List<Fish> fishList) {
        tableModel.setFishList(fishList);
        resultCountLabel.setText("查询结果：共 " + tableModel.getFishList().size() + " 条");
        onDataChange.run();
    }

    /** 清空表格数据与结果数量。 */
    public void clearData() {
        tableModel.setFishList(null);
        resultCountLabel.setText("查询结果：共 0 条");
        statusLabel.setText(connected ? "已清空条件" : "请先连接服务器");
        statusLabel.setForeground(null);
        onDataChange.run();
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

    /** 新增鱼类：打开表单 -> 后台发送 ADD -> 成功后重新 QUERY 刷新。 */
    private void addFish() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        Fish input = FishEditPanel.showDialog(this, null);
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
        Fish input = FishEditPanel.showDialog(this, selected);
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
        statusLabel.setForeground(new Color(24, 78, 119));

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
            statusLabel.setForeground(new Color(186, 48, 48));
            DialogUtil.showOperationFailed(this, error);
        } else {
            onUnsavedChange.run(); // CRUD 成功后标记未保存状态
            if (refreshed != null) {
                setData(refreshed);
            }
            if (refreshError != null) {
                statusLabel.setText(refreshError);
                statusLabel.setForeground(new Color(186, 48, 48));
                DialogUtil.showOperationFailed(this, refreshError);
            } else {
                statusLabel.setText(action + "成功");
                statusLabel.setForeground(new Color(28, 126, 74));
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

    public JLabel getResultCountLabel() {
        return resultCountLabel;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }
}
