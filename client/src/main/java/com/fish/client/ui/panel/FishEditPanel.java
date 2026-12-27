package com.fish.client.ui.panel;

import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 鱼类资料新增 / 修改表单。
 *
 * <p>以模态对话框形式展示；点击保存时先做前端校验并返回填写好的 Fish，
 * 网络请求由调用方放到后台线程执行，取消时返回 null 且不发送任何请求。</p>
 */
public class FishEditPanel extends JPanel {

    private final JTextField idField = new JTextField(16);
    private final JTextField nameCnField = new JTextField(16);
    private final JTextField scientificNameField = new JTextField(16);
    private final JTextField familyField = new JTextField(16);
    private final JTextField habitatField = new JTextField(16);
    private final JTextField maxLengthCmField = new JTextField(16);
    private final JTextField sourceRefField = new JTextField(16);
    private final JTextArea descriptionArea = new JTextArea(3, 16);
    private final JButton saveButton = new JButton("保存");
    private final JButton cancelButton = new JButton("取消");

    private final boolean editMode;

    public FishEditPanel(boolean editMode) {
        this.editMode = editMode;
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        add(createFormPanel(), BorderLayout.CENTER);
        add(createButtonPanel(), BorderLayout.SOUTH);

        // 修改模式下 id 只用于定位资料，不允许编辑
        if (editMode) {
            idField.setEditable(false);
            idField.setBackground(new Color(238, 241, 244));
            idField.setFocusable(false);
        }
    }

    /**
     * 弹出模态表单对话框。
     *
     * @param parent  父组件，用于居中与模态
     * @param initial 修改模式传入选中资料；新增模式传 null
     * @return 点击保存并通过校验时返回填写好的 Fish；取消时返回 null
     */
    public static Fish showDialog(Component parent, Fish initial) {
        boolean editMode = initial != null;
        FishEditPanel panel = new FishEditPanel(editMode);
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

        dialog.pack();
        dialog.setMinimumSize(new Dimension(500, 420));
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
        return submitted[0];
    }

    private JPanel createFormPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 6, 5, 6);
        c.anchor = GridBagConstraints.WEST;

        addRow(panel, c, 0, "编号 (id)：", idField);
        addRow(panel, c, 1, "中文名：", nameCnField);
        addRow(panel, c, 2, "学名：", scientificNameField);
        addRow(panel, c, 3, "所属科：", familyField);
        addRow(panel, c, 4, "生境：", habitatField);
        addRow(panel, c, 5, "最大体长 (cm)：", maxLengthCmField);
        addRow(panel, c, 6, "来源链接：", sourceRefField);

        c.gridx = 0;
        c.gridy = 7;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel("描述："), c);

        c.gridx = 1;
        c.gridwidth = 1;
        c.weightx = 1.0;
        c.fill = GridBagConstraints.BOTH;
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        panel.add(new JScrollPane(descriptionArea), c);
        return panel;
    }

    private void addRow(JPanel panel, GridBagConstraints c, int row,
                        String label, JComponent field) {
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel(label), c);

        c.gridx = 1;
        c.weightx = 1.0;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, c);
    }

    private JPanel createButtonPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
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
        familyField.setText(nullToEmpty(fish.getFamily()));
        habitatField.setText(nullToEmpty(fish.getHabitat()));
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
        familyField.setText("");
        habitatField.setText("");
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
        fish.setFamily(trimToNull(familyField.getText()));
        fish.setHabitat(trimToNull(habitatField.getText()));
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

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String trimToNull(String value) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
