package com.fish.client.ui.panel;

import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.model.FishTableModel;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 鱼类组合查询面板：查询条件、查询/清空按钮，并组合 {@link FishListPanel} 展示结果列表与增删改。
 *
 * <p>查询在后台线程执行，界面更新统一通过 SwingUtilities.invokeLater 回到 EDT；
 * 操作成功后更新列 surface板，文件操作后可按当前条件重新 QUERY 刷新列表。</p>
 *
 * <p>所属科、生境为下拉选择框，选项来自服务器完整工作数据的去重值（非当前查询结果），
 * 由登录进入主界面、刷新、文件操作成功与 CRUD 成功后按完整数据动态刷新。</p>
 */
public class FishQueryPanel extends JPanel {

    private static final Option ALL_OPTION = new Option("全部", "");
    private static final Comparator<String> CHINESE_ORDER =
            (a, b) -> Collator.getInstance(Locale.CHINESE).compare(a, b);

    private final Supplier<SocketClient> socketClientSupplier;
    private final FishListPanel listPanel;

    private final JTextField keywordField = new JTextField(14);
    private final JComboBox<Option> familyCombo = new JComboBox<>();
    private final JComboBox<Option> habitatCombo = new JComboBox<>();
    private final JComboBox<Option> sortFieldCombo = new JComboBox<>(
            new Option[]{new Option("不排序", ""), new Option("编号", "id"),
                    new Option("最大体长", "maxLengthCm")});
    private final JComboBox<Option> sortOrderCombo = new JComboBox<>(
            new Option[]{new Option("升序", "ASC"), new Option("降序", "DESC")});
    private final JButton queryButton = UIStyle.primaryButton("查询");
    private final JButton clearButton = UIStyle.secondaryButton("清空");

    private boolean busy;
    private volatile List<Fish> allFish = Collections.emptyList();

    public FishQueryPanel(Supplier<SocketClient> socketClientSupplier) {
        this(socketClientSupplier, () -> {});
    }

    public FishQueryPanel(Supplier<SocketClient> socketClientSupplier, Runnable onUnsavedChange) {
        this.socketClientSupplier = socketClientSupplier;
        familyCombo.addItem(ALL_OPTION);
        habitatCombo.addItem(ALL_OPTION);
        UIStyle.styleText(keywordField);
        UIStyle.styleCombo(familyCombo);
        UIStyle.styleCombo(habitatCombo);
        UIStyle.styleCombo(sortFieldCombo);
        UIStyle.styleCombo(sortOrderCombo);

        this.listPanel = new FishListPanel(
                socketClientSupplier, this::readCondition, onUnsavedChange,
                this::setQueryButtonsEnabled, this::refreshOptionsFromServer, this::getAllFish);
        setLayout(new BorderLayout(0, 14));
        setBackground(UIStyle.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        add(createConditionPanel(), BorderLayout.NORTH);
        add(listPanel, BorderLayout.CENTER);

        queryButton.addActionListener(event -> executeQuery());
        clearButton.addActionListener(event -> clear());
    }

    private JPanel createConditionPanel() {
        JPanel panel = UIStyle.card(new BorderLayout(0, 12), 16, 18, 16, 18);
        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);

        addFieldGroup(fields, 0, "关键词", keywordField, 1.8);
        addFieldGroup(fields, 1, "所属科", familyCombo, 1.0);
        addFieldGroup(fields, 2, "生境", habitatCombo, 0.8);
        addFieldGroup(fields, 3, "排序字段", sortFieldCombo, 1.0);
        addFieldGroup(fields, 4, "顺序", sortOrderCombo, 0.7);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.setBorder(BorderFactory.createEmptyBorder(22, 8, 0, 0));
        actions.add(queryButton);
        actions.add(clearButton);

        GridBagConstraints actionConstraints = new GridBagConstraints();
        actionConstraints.gridx = 5;
        actionConstraints.gridy = 0;
        actionConstraints.weightx = 0;
        actionConstraints.fill = GridBagConstraints.HORIZONTAL;
        actionConstraints.anchor = GridBagConstraints.SOUTH;
        fields.add(actions, actionConstraints);
        panel.add(fields, BorderLayout.CENTER);
        return panel;
    }

    /** 图标在上、标签在下的小分组，替代传统“标签：输入框”的横向表单行。 */
    private void addFieldGroup(JPanel panel, int x, String labelText,
                               JComponent field, double weight) {
        JPanel group = new JPanel(new BorderLayout(0, 6));
        group.setOpaque(false);
        JLabel label = new JLabel(labelText);
        label.setFont(UIStyle.font(12, Font.BOLD));
        label.setForeground(UIStyle.TEXT_SECONDARY);
        group.add(label, BorderLayout.NORTH);
        group.add(field, BorderLayout.CENTER);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = 0;
        c.weightx = weight;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 0, 10);
        panel.add(group, c);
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

    /** 打开鱼类详情弹窗的回调（由主界面接通）。 */
    public void setOnOpenDetail(Consumer<Fish> onOpenDetail) {
        listPanel.setOnOpenDetail(onOpenDetail);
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
        familyCombo.setSelectedIndex(0);
        habitatCombo.setSelectedIndex(0);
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
        Option familyOption = (Option) familyCombo.getSelectedItem();
        Option habitatOption = (Option) habitatCombo.getSelectedItem();
        return new String[]{
                keywordField.getText().trim(),
                familyOption == null ? "" : familyOption.value(),
                habitatOption == null ? "" : habitatOption.value(),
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
        listPanel.setStatus("查询中...", UIStyle.PRIMARY);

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
            listPanel.setStatus("查询失败：" + error, UIStyle.DANGER);
            DialogUtil.showQueryFailed(this, error);
        } else {
            listPanel.setData(result);
            if (result.isEmpty()) {
                listPanel.setStatus("没有符合条件的记录", UIStyle.TEXT_SECONDARY);
            } else {
                listPanel.setStatus("查询成功", UIStyle.SUCCESS);
            }
        }
        setBusy(false);
    }

    // ------------------------------------------------------------------
    // 所属科 / 生境选择框选项：始终来自服务器完整工作数据
    // ------------------------------------------------------------------

    /** 用服务器完整工作数据同时刷新所属科与生境选择框，并缓存完整数据供表单使用。 */
    public void updateOptionsFromAllData(List<Fish> allFish) {
        this.allFish = allFish == null ? Collections.emptyList() : new ArrayList<>(allFish);
        updateFamilyOptions(allFish);
        updateHabitatOptions(allFish);
    }

    /** 当前缓存的服务器完整工作数据（供新增/修改表单生成所属科、生境选项）。 */
    public List<Fish> getAllFish() {
        return allFish;
    }

    /** 用完整工作数据刷新所属科选择框，保留当前合法已选值。 */
    public void updateFamilyOptions(List<Fish> allFish) {
        updateOptions(familyCombo, distinctValues(allFish, Fish::getFamily));
    }

    /** 用完整工作数据刷新生境选择框，保留当前合法已选值。 */
    public void updateHabitatOptions(List<Fish> allFish) {
        updateOptions(habitatCombo, distinctValues(allFish, Fish::getHabitat));
    }

    /** 后台执行 REFRESH 获取服务器完整工作数据并更新两个选择框选项。 */
    public void refreshOptionsFromServer() {
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            return;
        }
        Thread worker = new Thread(() -> {
            List<Fish> allFish = null;
            try {
                allFish = new ClientFishService(client).refresh();
            } catch (ClientFishService.QueryException | RuntimeException ignored) {
                // 选项刷新失败时保留上一次选项，不影响当前查询与操作
            }
            List<Fish> finalAllFish = allFish;
            if (finalAllFish != null) {
                SwingUtilities.invokeLater(() -> updateOptionsFromAllData(finalAllFish));
            }
        }, "fish-options-refresh-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private void updateOptions(JComboBox<Option> combo, List<String> values) {
        String selected = selectedValue(combo);
        combo.removeAllItems();
        combo.addItem(ALL_OPTION);
        for (String value : values) {
            combo.addItem(new Option(value, value));
        }
        if (selected != null && !selected.isEmpty() && values.contains(selected)) {
            for (int i = 1; i < combo.getItemCount(); i++) {
                if (selected.equals(combo.getItemAt(i).value())) {
                    combo.setSelectedIndex(i);
                    return;
                }
            }
        }
        combo.setSelectedIndex(0);
    }

    private static String selectedValue(JComboBox<Option> combo) {
        Option option = (Option) combo.getSelectedItem();
        return option == null ? "" : option.value();
    }

    /** 从完整工作数据中提取去重、去空白、按中文自然序排列的字段取值。 */
    private static List<String> distinctValues(List<Fish> allFish,
                                               java.util.function.Function<Fish, String> extractor) {
        TreeSet<String> sorted = new TreeSet<>(CHINESE_ORDER);
        if (allFish != null) {
            for (Fish fish : allFish) {
                String value = extractor.apply(fish);
                if (value != null && !value.isBlank()) {
                    sorted.add(value.trim());
                }
            }
        }
        return new ArrayList<>(sorted);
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

    public JComboBox<Option> getFamilyField() {
        return familyCombo;
    }

    public JComboBox<Option> getHabitatField() {
        return habitatCombo;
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
