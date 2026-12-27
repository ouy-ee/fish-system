package com.fish.client.ui.panel;

import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.model.FishTableModel;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.Supplier;

/**
 * 鱼类组合查询面板：查询条件、查询/清空按钮、结果数量、状态提示和结果表格。
 *
 * <p>查询在后台线程执行，界面更新统一通过 SwingUtilities.invokeLater 回到 EDT。</p>
 */
public class FishQueryPanel extends JPanel {

    private final Supplier<SocketClient> socketClientSupplier;
    private final FishTableModel tableModel = new FishTableModel();
    private final JTable table = new JTable(tableModel);

    private final JTextField keywordField = new JTextField(14);
    private final JTextField familyField = new JTextField(10);
    private final JTextField habitatField = new JTextField(10);
    private final JComboBox<Option> sortFieldCombo = new JComboBox<>(
            new Option[]{new Option("最大体长", "maxLengthCm"), new Option("不排序", "")});
    private final JComboBox<Option> sortOrderCombo = new JComboBox<>(
            new Option[]{new Option("升序", "ASC"), new Option("降序", "DESC")});
    private final JButton queryButton = new JButton("查询");
    private final JButton clearButton = new JButton("清空");

    private final JLabel resultCountLabel = new JLabel("查询结果：共 0 条");
    private final JLabel statusLabel = new JLabel("请先连接服务器");

    private boolean connected;

    public FishQueryPanel(Supplier<SocketClient> socketClientSupplier) {
        this.socketClientSupplier = socketClientSupplier;
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(14, 20, 16, 20));
        add(createConditionPanel(), BorderLayout.NORTH);
        add(createResultPanel(), BorderLayout.CENTER);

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

    private JPanel createResultPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel header = new JPanel(new BorderLayout());
        resultCountLabel.setFont(resultCountLabel.getFont().deriveFont(Font.BOLD));
        header.add(resultCountLabel, BorderLayout.WEST);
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

    /** 连接状态变化时更新提示；查询按钮保持可点击以便提示“请先连接服务器”。 */
    public void setConnected(boolean connected) {
        this.connected = connected;
        if (!queryButton.isEnabled()) {
            return; // 查询进行中不覆盖“查询中...”状态
        }
        statusLabel.setText(connected ? "已连接，可以查询" : "请先连接服务器");
        statusLabel.setForeground(null);
    }

    /** 清空查询条件和结果表格。 */
    public void clear() {
        keywordField.setText("");
        familyField.setText("");
        habitatField.setText("");
        sortFieldCombo.setSelectedIndex(0);
        sortOrderCombo.setSelectedIndex(0);
        tableModel.setFishList(null);
        resultCountLabel.setText("查询结果：共 0 条");
        statusLabel.setText(connected ? "已清空条件" : "请先连接服务器");
        statusLabel.setForeground(null);
    }

    private void executeQuery() {
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            statusLabel.setText("请先连接服务器");
            DialogUtil.showConnectFirst(this);
            return;
        }

        String keyword = keywordField.getText().trim();
        String family = familyField.getText().trim();
        String habitat = habitatField.getText().trim();
        Option sortFieldOption = (Option) sortFieldCombo.getSelectedItem();
        Option sortOrderOption = (Option) sortOrderCombo.getSelectedItem();
        String sortField = sortFieldOption == null ? "" : sortFieldOption.value();
        String sortOrder = sortOrderOption == null ? "ASC" : sortOrderOption.value();

        ClientFishService service = new ClientFishService(client);
        queryButton.setEnabled(false);
        clearButton.setEnabled(false);
        statusLabel.setText("查询中...");
        statusLabel.setForeground(new Color(24, 78, 119));

        Thread queryThread = new Thread(() -> {
            List<Fish> result = null;
            String error = null;
            try {
                result = service.query(keyword, family, habitat, sortField, sortOrder);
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
            statusLabel.setText("查询失败：" + error);
            statusLabel.setForeground(new Color(186, 48, 48));
            DialogUtil.showQueryFailed(this, error);
        } else {
            tableModel.setFishList(result);
            resultCountLabel.setText("查询结果：共 " + result.size() + " 条");
            if (result.isEmpty()) {
                statusLabel.setText("没有符合条件的记录");
                statusLabel.setForeground(new Color(95, 99, 104));
            } else {
                statusLabel.setText("查询成功");
                statusLabel.setForeground(new Color(28, 126, 74));
            }
        }
        queryButton.setEnabled(true);
        clearButton.setEnabled(true);
    }

    public FishTableModel getTableModel() {
        return tableModel;
    }

    public JTable getTable() {
        return table;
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

    public JLabel getResultCountLabel() {
        return resultCountLabel;
    }

    public JLabel getStatusLabel() {
        return statusLabel;
    }

    /** 下拉框选项：显示中文标签，提交协议规定的字段值。 */
    public record Option(String label, String value) {
        @Override
        public String toString() {
            return label;
        }
    }
}
