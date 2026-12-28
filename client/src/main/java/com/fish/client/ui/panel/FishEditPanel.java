package com.fish.client.ui.panel;

import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * 鱼类资料新增 / 修改表单。
 *
 * <p>以模态对话框形式展示；点击保存时先做前端校验并返回填写好的 Fish，
 * 网络请求由调用方放到后台线程执行，取消时返回 null 且不发送任何请求。</p>
 *
 * <p>所属科、生境采用可编辑下拉选择框：选项来自服务器完整工作数据的去重值，
 * 允许输入新值以适配新增数据；修改模式下回填原值，即使不在选项列表中也保留显示。</p>
 */
public class FishEditPanel extends JPanel {

    private final JTextField idField = new JTextField(16);
    private final JTextField nameCnField = new JTextField(16);
    private final JTextField scientificNameField = new JTextField(16);
    private final JComboBox<String> familyCombo = new JComboBox<>();
    private final JComboBox<String> habitatCombo = new JComboBox<>();
    private final JTextField maxLengthCmField = new JTextField(16);
    private final JTextField sourceRefField = new JTextField(16);
    private final JTextArea descriptionArea = new JTextArea(3, 16);
    private final JButton saveButton = UIStyle.primaryButton("保存");
    private final JButton cancelButton = UIStyle.secondaryButton("取消");

    private final boolean editMode;

    public FishEditPanel(boolean editMode, List<Fish> allFish) {
        this.editMode = editMode;
        familyCombo.setEditable(true);
        habitatCombo.setEditable(true);
        UIStyle.styleText(idField);
        UIStyle.styleText(nameCnField);
        UIStyle.styleText(scientificNameField);
        UIStyle.styleCombo(familyCombo);
        UIStyle.styleCombo(habitatCombo);
        UIStyle.styleText(maxLengthCmField);
        UIStyle.styleText(sourceRefField);
        UIStyle.styleTextArea(descriptionArea);
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);

        fillComboOptions(familyCombo, distinctValues(allFish, Fish::getFamily));
        fillComboOptions(habitatCombo, distinctValues(allFish, Fish::getHabitat));

        setLayout(new BorderLayout());
        setBackground(UIStyle.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        JPanel card = UIStyle.card(new BorderLayout(0, 14), 18, 22, 16, 22);
        card.add(createFormPanel(), BorderLayout.CENTER);
        card.add(createButtonPanel(), BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);

        // 修改模式下 id 只用于定位资料，不允许编辑
        if (editMode) {
            idField.setEditable(false);
            idField.setBackground(UIStyle.PILL_BG);
            idField.setForeground(UIStyle.TEXT_SECONDARY);
            idField.setFocusable(false);
        }
    }

    /** 兼容入口：不传完整工作数据时表单选择框为空，仍可手动输入。 */
    public FishEditPanel(boolean editMode) {
        this(editMode, null);
    }

    /**
     * 弹出模态表单对话框。
     *
     * @param parent  父组件，用于居中与模态
     * @param initial 修改模式传入选中资料；新增模式传 null
     * @param allFish 服务器完整工作数据，用于生成所属科/生境选项，可为 null
     * @return 点击保存并通过校验时返回填写好的 Fish；取消时返回 null
     */
    public static Fish showDialog(Component parent, Fish initial, List<Fish> allFish) {
        boolean editMode = initial != null;
        FishEditPanel panel = new FishEditPanel(editMode, allFish);
        if (editMode) {
            panel.setFish(initial);
        }

        Window owner = parent instanceof Frame ? (Frame) parent
                : (parent instanceof Dialog ? (Dialog) parent : null);
        JDialog dialog = new JDialog(owner, editMode ? "修改鱼类资料" : "新增鱼类资料",
                Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setContentPane(panel);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        Fish[] submitted = new Fish[1];
        panel.saveButton.addActionListener(event -> {
            try {
                submitted[0] = panel.collectFish();
                dialog.dispose();
            } catch (IllegalArgumentException e) {
                DialogUtil.showValidationError(panel, e.getMessage());
            }
        });
        panel.cancelButton.addActionListener(event -> dialog.dispose());
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                submitted[0] = null;
            }
        });

        // Enter 保存、Esc 取消
        panel.getRootPane().setDefaultButton(panel.saveButton);
        KeyStroke esc = KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0);
        panel.getRootPane().registerKeyboardAction(
                event -> dialog.dispose(), esc, JComponent.WHEN_IN_FOCUSED_WINDOW);

        dialog.pack();
        dialog.setMinimumSize(new Dimension(560, 500));
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
        return submitted[0];
    }

    /** 兼容旧入口：不传完整工作数据。 */
    public static Fish showDialog(Component parent, Fish initial) {
        return showDialog(parent, initial, null);
    }

    private JPanel createFormPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 6, 6, 6);
        c.anchor = GridBagConstraints.WEST;

        addRow(panel, c, 0, "编号 (id) *：", idField);
        addRow(panel, c, 1, "中文名 *：", nameCnField);
        addRow(panel, c, 2, "学名：", scientificNameField);
        addRow(panel, c, 3, "所属科：", familyCombo);
        addRow(panel, c, 4, "生境：", habitatCombo);
        addRow(panel, c, 5, "最大体长 (cm)：", maxLengthCmField);
        addRow(panel, c, 6, "来源链接：", sourceRefField);

        c.gridx = 0;
        c.gridy = 7;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.NORTHWEST;
        panel.add(formLabel("描述："), c);

        c.gridx = 1;
        c.gridwidth = 1;
        c.weightx = 1.0;
        c.weighty = 1.0;
        c.fill = GridBagConstraints.BOTH;
        JScrollPane descScroll = new JScrollPane(descriptionArea);
        UIStyle.styleScrollPane(descScroll);
        descScroll.setPreferredSize(new Dimension(320, 110));
        panel.add(descScroll, c);
        return panel;
    }

    private void addRow(JPanel panel, GridBagConstraints c, int row,
                        String label, JComponent field) {
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.weightx = 0;
        c.weighty = 0;
        c.fill = GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.WEST;
        panel.add(formLabel(label), c);

        c.gridx = 1;
        c.weightx = 1.0;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, c);
    }

    private JLabel formLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(UIStyle.font(13, Font.BOLD));
        label.setForeground(UIStyle.TEXT);
        return label;
    }

    private JPanel createButtonPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        panel.setOpaque(false);
        panel.add(saveButton);
        panel.add(cancelButton);
        return panel;
    }

    /** 将选中资料加载到表单（修改模式）。 */
    public void setFish(Fish fish) {
        if (fish == null) {
            clearForm();
            return;
        }
        idField.setText(nullToEmpty(fish.getId()));
        nameCnField.setText(nullToEmpty(fish.getNameCn()));
        scientificNameField.setText(nullToEmpty(fish.getScientificName()));
        setComboValue(familyCombo, fish.getFamily());
        setComboValue(habitatCombo, fish.getHabitat());
        maxLengthCmField.setText(fish.getMaxLengthCm() == null
                ? "" : String.valueOf(fish.getMaxLengthCm()));
        sourceRefField.setText(nullToEmpty(fish.getSourceRef()));
        descriptionArea.setText(nullToEmpty(fish.getDescription()));
    }

    /** 清空表单内容。 */
    public void clearForm() {
        idField.setText("");
        nameCnField.setText("");
        scientificNameField.setText("");
        familyCombo.setSelectedItem("");
        habitatCombo.setSelectedItem("");
        maxLengthCmField.setText("");
        sourceRefField.setText("");
        descriptionArea.setText("");
    }

    /**
     * 读取并校验表单内容，返回可直接提交给服务层的 Fish。
     *
     * @throws IllegalArgumentException 前端校验失败，携带面向用户的中文提示
     */
    public Fish collectFish() throws IllegalArgumentException {
        String id = idField.getText().trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("鱼类编号不能为空");
        }
        String nameCn = nameCnField.getText().trim();
        if (nameCn.isEmpty()) {
            throw new IllegalArgumentException("中文名不能为空");
        }

        Double maxLengthCm = null;
        String lengthText = maxLengthCmField.getText().trim();
        if (!lengthText.isEmpty()) {
            double parsed;
            try {
                parsed = Double.parseDouble(lengthText);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("最大体长必须是合法数字");
            }
            if (Double.isNaN(parsed) || Double.isInfinite(parsed) || parsed < 0) {
                throw new IllegalArgumentException("最大体长不能是负数");
            }
            maxLengthCm = parsed;
        }

        Fish fish = new Fish();
        fish.setId(id);
        fish.setNameCn(nameCn);
        fish.setScientificName(trimToNull(scientificNameField.getText()));
        fish.setFamily(trimToNull(comboText(familyCombo)));
        fish.setHabitat(trimToNull(comboText(habitatCombo)));
        fish.setMaxLengthCm(maxLengthCm);
        fish.setSourceRef(trimToNull(sourceRefField.getText()));
        fish.setDescription(trimToNull(descriptionArea.getText()));
        return fish;
    }

    public boolean isEditMode() {
        return editMode;
    }

    public JButton getSaveButton() {
        return saveButton;
    }

    public JButton getCancelButton() {
        return cancelButton;
    }

    public JComboBox<String> getFamilyCombo() {
        return familyCombo;
    }

    public JComboBox<String> getHabitatCombo() {
        return habitatCombo;
    }

    private static void fillComboOptions(JComboBox<String> combo, List<String> options) {
        combo.removeAllItems();
        for (String option : options) {
            combo.addItem(option);
        }
    }

    /** 回填组合框：即使原值不在选项列表中也保留显示，不被清空。 */
    private static void setComboValue(JComboBox<String> combo, String value) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            combo.setSelectedItem("");
            return;
        }
        boolean exists = false;
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (normalized.equals(combo.getItemAt(i))) {
                exists = true;
                break;
            }
        }
        if (!exists) {
            combo.insertItemAt(normalized, 0);
        }
        combo.setSelectedItem(normalized);
    }

    private static String comboText(JComboBox<String> combo) {
        Object item = combo.getSelectedItem();
        return item == null ? "" : String.valueOf(item);
    }

    /** 从完整工作数据中提取去重、去空白、按中文自然序排列的字段取值。 */
    private static List<String> distinctValues(List<Fish> allFish,
                                               Function<Fish, String> extractor) {
        TreeSet<String> sorted = new TreeSet<>(Collator.getInstance(Locale.CHINESE));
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

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String trimToNull(String value) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
