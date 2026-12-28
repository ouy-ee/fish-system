package com.fish.client.ui.panel;

import com.fish.client.model.FishDetail;
import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.model.FishTableModel;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.fish.client.util.ImageLoader;
import com.fish.common.model.Fish;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 鱼类资料对比面板：第一条/第二条鱼类选择框、对比按钮、左右两列字段与差异突出显示。
 *
 * <p>必须选择两条不同的鱼类资料；空值和“未知”统一显示；只对比当前服务器数据中的资料，
 * 对比过程不修改原资料。</p>
 */
public class ComparePanel extends JPanel {

    private static final String[] FIELD_LABELS = {
            "编号", "中文名", "学名", "所属科", "生境", "最大体长(cm)", "来源", "描述"
    };

    private final JComboBox<FishOption> firstCombo = new JComboBox<>();
    private final JComboBox<FishOption> secondCombo = new JComboBox<>();
    private final JButton compareButton = UIStyle.primaryButton("对比");
    private final CompareTableModel tableModel = new CompareTableModel();
    private final JTable table = new JTable(tableModel);
    private final CardLayout resultCards = new CardLayout();
    private final JPanel resultCardsPanel = new JPanel(resultCards);
    private final JLabel firstImageLabel = new JLabel(ImageLoader.PLACEHOLDER, SwingConstants.CENTER);
    private final JLabel secondImageLabel = new JLabel(ImageLoader.PLACEHOLDER, SwingConstants.CENTER);

    private final List<Fish> fishes = new ArrayList<>();
    private final Supplier<SocketClient> socketClientSupplier;

    public ComparePanel() {
        this(() -> null);
    }

    public ComparePanel(Supplier<SocketClient> socketClientSupplier) {
        this.socketClientSupplier = socketClientSupplier == null ? () -> null : socketClientSupplier;
        UIStyle.styleCombo(firstCombo);
        UIStyle.styleCombo(secondCombo);
        setLayout(new BorderLayout(0, 14));
        setBackground(UIStyle.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        add(createSelectPanel(), BorderLayout.NORTH);
        add(createResultPanel(), BorderLayout.CENTER);

        compareButton.addActionListener(event -> compare());
    }

    private JPanel createSelectPanel() {
        JPanel panel = UIStyle.card(new BorderLayout(), 14, 18, 14, 18);
        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        addSelectGroup(fields, 0, "第一条", firstCombo, 1.0);
        addSelectGroup(fields, 1, "第二条", secondCombo, 1.0);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false);
        actions.setBorder(BorderFactory.createEmptyBorder(22, 12, 0, 0));
        actions.add(compareButton);
        GridBagConstraints actionConstraints = new GridBagConstraints();
        actionConstraints.gridx = 2;
        actionConstraints.gridy = 0;
        actionConstraints.weightx = 0;
        actionConstraints.fill = GridBagConstraints.HORIZONTAL;
        actionConstraints.anchor = GridBagConstraints.SOUTH;
        fields.add(actions, actionConstraints);
        panel.add(fields, BorderLayout.CENTER);
        return panel;
    }

    private void addSelectGroup(JPanel panel, int x, String labelText,
                                JComboBox<FishOption> combo, double weight) {
        JPanel group = new JPanel(new BorderLayout(0, 6));
        group.setOpaque(false);
        JLabel label = new JLabel(labelText);
        label.setFont(UIStyle.font(12, Font.BOLD));
        label.setForeground(UIStyle.TEXT_SECONDARY);
        group.add(label, BorderLayout.NORTH);
        group.add(combo, BorderLayout.CENTER);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = 0;
        c.weightx = weight;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 0, 12);
        panel.add(group, c);
    }

    private JPanel createResultPanel() {
        JPanel panel = UIStyle.card(new BorderLayout(), 14, 16, 14, 16);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setOpaque(false);

        UIStyle.styleTable(table);
        table.setRowHeight(30);
        table.setAutoCreateRowSorter(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(110);
        table.getColumnModel().getColumn(1).setPreferredWidth(280);
        table.getColumnModel().getColumn(2).setPreferredWidth(280);
        table.setDefaultRenderer(Object.class, new DifferenceRenderer());
        JScrollPane scroll = new JScrollPane(table);
        UIStyle.styleScrollPane(scroll);
        content.add(scroll, BorderLayout.CENTER);

        // 两张图片沿右侧纵向排列，使中间字段表格获得完整的纵向空间，一屏即可看到全部差异。
        JPanel imageColumn = new JPanel(new GridLayout(2, 1, 0, 12));
        imageColumn.setOpaque(false);
        imageColumn.setPreferredSize(new Dimension(214, 10));
        imageColumn.add(createImageCard("第一条图片", firstImageLabel));
        imageColumn.add(createImageCard("第二条图片", secondImageLabel));
        content.add(imageColumn, BorderLayout.EAST);

        resultCardsPanel.setOpaque(false);
        resultCardsPanel.add(createPlaceholderPanel(), "empty");
        resultCardsPanel.add(content, "result");
        resultCards.show(resultCardsPanel, "empty");
        panel.add(resultCardsPanel, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createImageCard(String caption, JLabel imageLabel) {
        JPanel card = UIStyle.card(new BorderLayout(0, 6), 8, 8, 8, 8);
        JLabel title = new JLabel(caption);
        title.setFont(UIStyle.font(11, Font.BOLD));
        title.setForeground(UIStyle.TEXT_SECONDARY);
        imageLabel.setPreferredSize(new Dimension(196, 112));
        imageLabel.setForeground(UIStyle.TEXT_SECONDARY);
        imageLabel.setHorizontalAlignment(SwingConstants.CENTER);
        imageLabel.setVerticalAlignment(SwingConstants.CENTER);
        card.add(title, BorderLayout.NORTH);
        card.add(imageLabel, BorderLayout.CENTER);
        return card;
    }

    private JPanel createPlaceholderPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("选择两条鱼类开始对比");
        title.setFont(UIStyle.boldFont(16));
        title.setForeground(UIStyle.TEXT);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel label = new JLabel("从上方选择不同的鱼类资料，点击“对比”查看字段差异与图片");
        label.setFont(UIStyle.font(12, Font.PLAIN));
        label.setForeground(UIStyle.TEXT_SECONDARY);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);

        box.add(title);
        box.add(Box.createVerticalStrut(6));
        box.add(label);
        panel.add(box);
        return panel;
    }

    /** 用当前服务器数据刷新可选鱼类列表（保留已选中的 id）。 */
    public void setFishList(List<Fish> fishList) {
        String firstId = selectedId(firstCombo);
        String secondId = selectedId(secondCombo);
        fishes.clear();
        if (fishList != null) {
            fishes.addAll(fishList);
        }
        firstCombo.removeAllItems();
        secondCombo.removeAllItems();
        firstCombo.addItem(new FishOption(null, "请选择第一条鱼类"));
        secondCombo.addItem(new FishOption(null, "请选择第二条鱼类"));
        for (Fish fish : fishes) {
            firstCombo.addItem(new FishOption(fish.getId(), label(fish)));
            secondCombo.addItem(new FishOption(fish.getId(), label(fish)));
        }
        selectById(firstCombo, firstId);
        selectById(secondCombo, secondId);
    }

    /** 将一条鱼类加入对比选择框，优先填入空位，便于从详情面板一键加入。 */
    public void selectFish(Fish fish) {
        if (fish == null || fish.getId() == null) {
            return;
        }
        if (firstCombo.getSelectedIndex() <= 0) {
            selectById(firstCombo, fish.getId());
        } else if (secondCombo.getSelectedIndex() <= 0) {
            selectById(secondCombo, fish.getId());
        } else {
            selectById(secondCombo, fish.getId());
        }
    }

    private void compare() {
        FishOption first = (FishOption) firstCombo.getSelectedItem();
        FishOption second = (FishOption) secondCombo.getSelectedItem();
        if (first == null || first.id() == null || second == null || second.id() == null) {
            DialogUtil.showCompareSelectionError(this, "请选择两条鱼类资料进行对比");
            return;
        }
        if (Objects.equals(first.id(), second.id())) {
            DialogUtil.showCompareSelectionError(this, "两条鱼类不能是同一条记录，请选择不同的资料");
            return;
        }
        Fish left = findFish(first.id());
        Fish right = findFish(second.id());
        if (left == null || right == null) {
            DialogUtil.showCompareSelectionError(this, "所选资料已不存在，请先刷新列表");
            return;
        }
        tableModel.setComparison(left, right);
        resultCards.show(resultCardsPanel, "result");
        // 先用受控 fishId 立即展示，再后台通过 GET_DETAIL 获取服务器返回的 imagePath
        showImage(firstImageLabel, left.getId(), null);
        showImage(secondImageLabel, right.getId(), null);
        loadCompareImages(left.getId(), right.getId());
    }

    /** 后台获取两条鱼类的 GET_DETAIL，按服务器受控 imagePath 更新并排图片。 */
    private void loadCompareImages(String leftId, String rightId) {
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            return;
        }
        Thread worker = new Thread(() -> {
            ClientFishService service = new ClientFishService(client);
            FishDetail leftDetail = null;
            FishDetail rightDetail = null;
            try {
                leftDetail = service.getDetail(leftId);
            } catch (ClientFishService.QueryException | RuntimeException ignored) {
                // 详情获取失败时保留受控 fishId 兜底图片
            }
            try {
                rightDetail = service.getDetail(rightId);
            } catch (ClientFishService.QueryException | RuntimeException ignored) {
                // 同上
            }
            FishDetail finalLeft = leftDetail;
            FishDetail finalRight = rightDetail;
            SwingUtilities.invokeLater(() -> {
                if (!leftId.equals(selectedId(firstCombo)) || !rightId.equals(selectedId(secondCombo))) {
                    return; // 用户已改变选择，丢弃过期响应
                }
                showImage(firstImageLabel, leftId,
                        finalLeft == null ? null : finalLeft.imagePath(), finalLeft != null);
                showImage(secondImageLabel, rightId,
                        finalRight == null ? null : finalRight.imagePath(), finalRight != null);
            });
        }, "fish-compare-image-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private Fish findFish(String id) {
        for (Fish fish : fishes) {
            if (id != null && id.equals(fish.getId())) {
                return fish;
            }
        }
        return null;
    }

    private static void showImage(JLabel label, String fishId, String imagePath) {
        showImage(label, fishId, imagePath, false);
    }

    private static void showImage(JLabel label, String fishId, String imagePath, boolean fromDetail) {
        ImageIcon icon = null;
        try {
            // GET_DETAIL 已明确 imagePath 为 null 时显示占位，不再用本地文件兜底
            if (fromDetail && imagePath == null) {
                icon = null;
            } else if (imagePath != null) {
                icon = ImageLoader.loadByPath(imagePath, 196, 112);
            } else {
                icon = ImageLoader.load(fishId, 196, 112);
            }
        } catch (RuntimeException ignored) {
            // 统一显示“暂无图片或图片加载失败”
        }
        if (icon == null) {
            label.setIcon(null);
            label.setText(ImageLoader.PLACEHOLDER);
        } else {
            label.setIcon(icon);
            label.setText("");
        }
    }

    private static String label(Fish fish) {
        String name = nullToEmpty(fish.getNameCn());
        return fish.getId() + (name.equals(FishTableModel.UNKNOWN_LENGTH) ? "" : " / " + name);
    }

    private static String nullToEmpty(String value) {
        return value == null || value.isBlank() ? FishTableModel.UNKNOWN_LENGTH : value;
    }

    private static String selectedId(JComboBox<FishOption> combo) {
        FishOption option = (FishOption) combo.getSelectedItem();
        return option == null ? null : option.id();
    }

    private static void selectById(JComboBox<FishOption> combo, String id) {
        if (id == null) {
            return;
        }
        for (int i = 0; i < combo.getItemCount(); i++) {
            FishOption option = combo.getItemAt(i);
            if (option != null && id.equals(option.id())) {
                combo.setSelectedIndex(i);
                return;
            }
        }
    }

    public JComboBox<FishOption> getFirstCombo() {
        return firstCombo;
    }

    public JComboBox<FishOption> getSecondCombo() {
        return secondCombo;
    }

    public JButton getCompareButton() {
        return compareButton;
    }

    public JTable getTable() {
        return table;
    }

    public CompareTableModel getTableModel() {
        return tableModel;
    }

    /** 下拉选项：显示 id + 中文名，内部保存 id。 */
    public record FishOption(String id, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    /** 对比结果表格模型：字段 + 左值 + 右值，并提供差异标记。 */
    public static class CompareTableModel extends AbstractTableModel {
        private final String[] leftValues = new String[FIELD_LABELS.length];
        private final String[] rightValues = new String[FIELD_LABELS.length];
        private boolean hasComparison;

        public void setComparison(Fish left, Fish right) {
            leftValues[0] = nullToEmpty(left.getId());
            leftValues[1] = nullToEmpty(left.getNameCn());
            leftValues[2] = nullToEmpty(left.getScientificName());
            leftValues[3] = nullToEmpty(left.getFamily());
            leftValues[4] = nullToEmpty(left.getHabitat());
            leftValues[5] = left.getMaxLengthCm() == null
                    ? FishTableModel.UNKNOWN_LENGTH : String.valueOf(left.getMaxLengthCm());
            leftValues[6] = nullToEmpty(left.getSourceRef());
            leftValues[7] = nullToEmpty(left.getDescription());

            rightValues[0] = nullToEmpty(right.getId());
            rightValues[1] = nullToEmpty(right.getNameCn());
            rightValues[2] = nullToEmpty(right.getScientificName());
            rightValues[3] = nullToEmpty(right.getFamily());
            rightValues[4] = nullToEmpty(right.getHabitat());
            rightValues[5] = right.getMaxLengthCm() == null
                    ? FishTableModel.UNKNOWN_LENGTH : String.valueOf(right.getMaxLengthCm());
            rightValues[6] = nullToEmpty(right.getSourceRef());
            rightValues[7] = nullToEmpty(right.getDescription());
            hasComparison = true;
            fireTableDataChanged();
        }

        public boolean isDifferent(int row) {
            return hasComparison && !Objects.equals(leftValues[row], rightValues[row]);
        }

        @Override
        public int getRowCount() {
            return FIELD_LABELS.length;
        }

        @Override
        public int getColumnCount() {
            return 3;
        }

        @Override
        public String getColumnName(int column) {
            return switch (column) {
                case 0 -> "字段";
                case 1 -> "第一条";
                case 2 -> "第二条";
                default -> "";
            };
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            return switch (columnIndex) {
                case 0 -> FIELD_LABELS[rowIndex];
                case 1 -> hasComparison ? leftValues[rowIndex] : "";
                case 2 -> hasComparison ? rightValues[rowIndex] : "";
                default -> "";
            };
        }
    }

    /** 差异行以浅色高亮显示，字段列加粗。 */
    private static class DifferenceRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            Component component = super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            CompareTableModel model = (CompareTableModel) table.getModel();
            setBorder(BorderFactory.createEmptyBorder(2, 10, 2, 10));
            setVerticalAlignment(SwingConstants.CENTER);
            if (isSelected) {
                return component;
            }
            if (model.isDifferent(row)) {
                component.setBackground(UIStyle.color("#FFF5E8"));
                component.setForeground(UIStyle.color("#93541D"));
            } else {
                component.setBackground(row % 2 == 0 ? UIStyle.CARD_BG : UIStyle.TABLE_STRIPE_BG);
                component.setForeground(UIStyle.TEXT);
            }
            setFont(UIStyle.font(UIStyle.FONT_SIZE_BODY, column == 0 ? Font.BOLD : Font.PLAIN));
            return component;
        }
    }
}
