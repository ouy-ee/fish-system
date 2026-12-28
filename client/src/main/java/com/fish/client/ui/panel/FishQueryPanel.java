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
 * 鱼类组合查询面板：查询条件、查询/清空按钮，并组合 {@link FishListPanel} 展示结果列表与增删改。
 *
 * <p>查询在后台线程执行，界面更新统一通过 SwingUtilities.invokeLater 回到 EDT；
 * 操作成功后更新列表面板，文件操作后可按当前条件重新 QUERY 刷新列表。</p>
 *
 * <p>结果表格、结果数量、状态提示和增删改按钮及逻辑已拆分到 {@link FishListPanel}；
 * 本类保留原有的公开访问方法作为委托，以保持与主界面及既有联调代码兼容。</p>
 */
public class FishQueryPanel extends JPanel {

    private final Supplier<SocketClient> socketClientSupplier;
    private final FishListPanel listPanel;

    private final JTextField keywordField = new JTextField(14);
    private final JTextField familyField = new JTextField(10);
    private final JTextField habitatField = new JTextField(10);
    private final JComboBox<Option> sortFieldCombo = new JComboBox<>(
            new Option[]{new Option("最大体长", "maxLengthCm"), new Option("不排序", "")});
    private final JComboBox<Option> sortOrderCombo = new JComboBox<>(
            new Option[]{new Option("升序", "ASC"), new Option("降序", "DESC")});
    private final JButton queryButton = new JButton("查询");
    private final JButton clearButton = new JButton("清空");

    private boolean busy;

    public FishQueryPanel(Supplier<SocketClient> socketClientSupplier) {
        this(socketClientSupplier, () -> {});
    }

    public FishQueryPanel(Supplier<SocketClient> socketClientSupplier, Runnable onUnsavedChange) {
        this.socketClientSupplier = socketClientSupplier;
        this.listPanel = new FishListPanel(
                socketClientSupplier, this::readCondition, onUnsavedChange, this::setQueryButtonsEnabled);
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(14, 20, 16, 20));
        add(createConditionPanel(), BorderLayout.NORTH);
        add(listPanel, BorderLayout.CENTER);

        queryButton.addActionListener(event -> executeQuery());
        clearButton.addActionListener(event -> clear());
    }

    private JPanel createConditionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 6, 6, 6);
        c.anchor = GridBagConstraints.WEST;

        // 第一行：关键词、所属科、生境
        addField(panel, c, 0, 0, "关键词：", keywordField, 1.0);
        addField(panel, c, 2, 0, "所属科：", familyField, 0.8);
        addField(panel, c, 4, 0, "生境：", habitatField, 0.8);

        // 第二行：排序字段、顺序、查询、清空
        c.gridx = 0;
        c.gridy = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel("排序字段："), c);

        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1.0;
        panel.add(sortFieldCombo, c);

        c.gridx = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        panel.add(new JLabel("顺序："), c);

        c.gridx = 3;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 0.8;
        panel.add(sortOrderCombo, c);

        c.gridx = 4;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        panel.add(queryButton, c);

        c.gridx = 5;
        panel.add(clearButton, c);
        return panel;
    }

    private void addField(JPanel panel, GridBagConstraints c, int labelX, int row,
                          String label, JComponent field, double weight) {
        c.gridx = labelX;
        c.gridy = row;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel(label), c);

        c.gridx = labelX + 1;
        c.weightx = weight;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, c);
    }

    /** 连接状态变化时更新列表面板提示；各按钮保持可点击以便提示“请先连接服务器”。 */
    public void setConnected(boolean connected) {
        listPanel.setConnected(connected);
    }

    /** 设置 sessionId 提供者，由列表面板在增删改请求中携带。 */
    public void setSessionIdSupplier(Supplier<String> sessionIdSupplier) {
        listPanel.setSessionIdSupplier(sessionIdSupplier);
    }

    /** 按角色权限控制增删改按钮显示状态（不代替服务端权限校验）。 */
    public void setPermissionPredicate(Predicate<String> permissionPredicate) {
        listPanel.setPermissionPredicate(permissionPredicate);
    }

    /** 按当前查询条件重新向服务器查询，用于文件操作后刷新列表。 */
    public void refresh() {
        SocketClient client = socketClientSupplier.get();
        if (client != null && client.isConnected() && !busy) {
            executeQuery();
        }
    }

    /** 清空查询条件和结果表格。 */
    public void clear() {
        keywordField.setText("");
        familyField.setText("");
        habitatField.setText("");
        sortFieldCombo.setSelectedIndex(0);
        sortOrderCombo.setSelectedIndex(0);
        listPanel.clearData();
    }

    /** 统一控制查询区域按钮与列表面板按钮的可用状态，防止请求进行中重复点击。 */
    private void setBusy(boolean busy) {
        this.busy = busy;
        setQueryButtonsEnabled(!busy);
        listPanel.setExternalBusy(busy);
    }

    /** 由列表面板在增删改进行中回调，仅启用/禁用查询区域按钮，避免递归。 */
    private void setQueryButtonsEnabled(boolean enabled) {
        queryButton.setEnabled(enabled);
        clearButton.setEnabled(enabled);
    }

    private SocketClient requireConnectedClient() {
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(this);
            listPanel.setStatus("请先连接服务器", null);
            return null;
        }
        return client;
    }

    /** 在 EDT 读取当前查询条件，供后台线程查询使用。 */
    private String[] readCondition() {
        Option sortFieldOption = (Option) sortFieldCombo.getSelectedItem();
        Option sortOrderOption = (Option) sortOrderCombo.getSelectedItem();
        return new String[]{
                keywordField.getText().trim(),
                familyField.getText().trim(),
                habitatField.getText().trim(),
                sortFieldOption == null ? "" : sortFieldOption.value(),
                sortOrderOption == null ? "ASC" : sortOrderOption.value()
        };
    }

    private void executeQuery() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }

        String[] condition = readCondition();
        setBusy(true);
        listPanel.setStatus("查询中...", new Color(24, 78, 119));

        Thread queryThread = new Thread(() -> {
            List<Fish> result = null;
            String error = null;
            try {
                result = new ClientFishService(client).query(
                        condition[0], condition[1], condition[2], condition[3], condition[4]);
            } catch (ClientFishService.QueryException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "查询失败，请稍后重试";
            }
            List<Fish> finalResult = result;
            String finalError = error;
            SwingUtilities.invokeLater(() -> applyQueryResult(finalResult, finalError));
        }, "fish-query-thread");
        queryThread.setDaemon(true);
        queryThread.start();
    }

    private void applyQueryResult(List<Fish> result, String error) {
        if (error != null) {
            listPanel.setStatus("查询失败：" + error, new Color(186, 48, 48));
            DialogUtil.showQueryFailed(this, error);
        } else {
            listPanel.setData(result);
            if (result.isEmpty()) {
                listPanel.setStatus("没有符合条件的记录", new Color(95, 99, 104));
            } else {
                listPanel.setStatus("查询成功", new Color(28, 126, 74));
            }
        }
        setBusy(false);
    }

    /** 设置选中行变化回调（供详情/批注/对比面板联动）。 */
    public void setOnSelectionChange(Consumer<Fish> onSelectionChange) {
        listPanel.setOnSelectionChange(onSelectionChange);
    }

    /** 设置表格数据变化回调（例如同步鱼类对比下拉框）。 */
    public void setOnDataChange(Runnable onDataChange) {
        listPanel.setOnDataChange(onDataChange);
    }

    /** 获取当前选中的鱼类资料，未选中返回 null。 */
    public Fish getSelectedFish() {
        return listPanel.getSelectedFishOrNull();
    }

    public FishListPanel getListPanel() {
        return listPanel;
    }

    public FishTableModel getTableModel() {
        return listPanel.getTableModel();
    }

    public JTable getTable() {
        return listPanel.getTable();
    }

    public JTextField getKeywordField() {
        return keywordField;
    }

    public JTextField getFamilyField() {
        return familyField;
    }

    public JTextField getHabitatField() {
        return habitatField;
    }

    public JComboBox<Option> getSortFieldCombo() {
        return sortFieldCombo;
    }

    public JComboBox<Option> getSortOrderCombo() {
        return sortOrderCombo;
    }

    public JButton getQueryButton() {
        return queryButton;
    }

    public JButton getClearButton() {
        return clearButton;
    }

    public JButton getAddButton() {
        return listPanel.getAddButton();
    }

    public JButton getUpdateButton() {
        return listPanel.getUpdateButton();
    }

    public JButton getDeleteButton() {
        return listPanel.getDeleteButton();
    }

    public JLabel getResultCountLabel() {
        return listPanel.getResultCountLabel();
    }

    public JLabel getStatusLabel() {
        return listPanel.getStatusLabel();
    }

    /** 下拉框选项：显示中文标签，提交协议规定的字段值。 */
    public record Option(String label, String value) {
        @Override
        public String toString() {
            return label;
        }
    }
}
