package com.fish.client.ui.panel;

import com.fish.client.model.Annotation;
import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientAnnotationService;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.Supplier;

/**
 * 鱼类批注面板：当前鱼类名称/id、批注列表（含作者与时间）、批注输入框与添加批注按钮。
 *
 * <p>添加批注前检查鱼类是否存在，成功后刷新批注列表；只显示当前鱼类的批注；
 * 所有网络请求放后台线程，界面更新统一使用 SwingUtilities.invokeLater。</p>
 */
public class AnnotationPanel extends JPanel {

    private final Supplier<SocketClient> socketClientSupplier;
    private final Supplier<String> nicknameSupplier;
    private final ClientAnnotationService annotationService;

    private final JLabel fishLabel = new JLabel("当前鱼类：未选择");
    private final JLabel connectionLabel = new JLabel("未连接", SwingConstants.RIGHT);
    private final DefaultListModel<String> listModel = new DefaultListModel<>();
    private final JList<String> annotationList = new JList<>(listModel);
    private final JTextField inputField = new JTextField();
    private final JButton addButton = UIStyle.primaryButton("添加批注");

    private Fish currentFish;
    private boolean busy;

    public AnnotationPanel(Supplier<SocketClient> socketClientSupplier,
                           Supplier<String> nicknameSupplier) {
        this.socketClientSupplier = socketClientSupplier;
        this.nicknameSupplier = nicknameSupplier;
        this.annotationService = new ClientAnnotationService(socketClientSupplier);
        setLayout(new BorderLayout());
        setBackground(UIStyle.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        JPanel card = UIStyle.card(new BorderLayout(0, 12), 16, 18, 16, 18);
        card.add(createHeaderPanel(), BorderLayout.NORTH);
        card.add(createListPanel(), BorderLayout.CENTER);
        card.add(createInputPanel(), BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);

        addButton.addActionListener(event -> addAnnotation());
        inputField.addActionListener(event -> addAnnotation());
    }

    private JPanel createHeaderPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        titleRow.setOpaque(false);
        JLabel title = new JLabel("鱼类批注");
        title.setFont(UIStyle.boldFont(UIStyle.FONT_SIZE_SECTION));
        title.setForeground(UIStyle.TEXT);
        titleRow.add(title);
        fishLabel.setFont(UIStyle.font(12, Font.PLAIN));
        fishLabel.setForeground(UIStyle.TEXT_SECONDARY);
        titleRow.add(fishLabel);
        panel.add(titleRow, BorderLayout.WEST);
        connectionLabel.setFont(UIStyle.font(12, Font.BOLD));
        connectionLabel.setForeground(UIStyle.TEXT_SECONDARY);
        panel.add(connectionLabel, BorderLayout.EAST);
        return panel;
    }

    /** 连接状态变化：更新在线提示；连接成功时重新加载当前鱼类批注。 */
    public void setConnected(boolean connected) {
        SwingUtilities.invokeLater(() -> {
            connectionLabel.setText(connected ? "在线" : "未连接");
            connectionLabel.setForeground(connected ? UIStyle.SUCCESS : UIStyle.DANGER);
            if (!connected) {
                listModel.clear();
                listModel.addElement("请先连接服务器");
            }
        });
        if (connected && currentFish != null) {
            loadAnnotations(currentFish.getId());
        }
    }

    private JPanel createListPanel() {
        annotationList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UIStyle.styleList(annotationList);
        JScrollPane scroll = new JScrollPane(annotationList);
        UIStyle.styleScrollPane(scroll);
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createInputPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 0));
        panel.setOpaque(false);
        UIStyle.styleText(inputField);
        panel.add(inputField, BorderLayout.CENTER);
        panel.add(addButton, BorderLayout.EAST);
        return panel;
    }

    /** 切换当前鱼类并后台加载该鱼类的批注列表。 */
    public void setFish(Fish fish) {
        this.currentFish = fish;
        SwingUtilities.invokeLater(() -> {
            if (fish == null) {
                fishLabel.setText("当前鱼类：未选择");
                listModel.clear();
                inputField.setText("");
            } else {
                String name = fish.getNameCn() == null || fish.getNameCn().isBlank()
                        ? "" : " / " + fish.getNameCn();
                fishLabel.setText("当前鱼类：" + fish.getId() + name);
                listModel.clear();
                listModel.addElement("正在加载批注...");
            }
        });
        if (fish != null) {
            loadAnnotations(fish.getId());
        }
    }

    /** 后台查询当前鱼类的批注列表。 */
    public void loadAnnotations(String fishId) {
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            SwingUtilities.invokeLater(() -> {
                listModel.clear();
                listModel.addElement("请先连接服务器");
            });
            return;
        }
        busy = true;
        setAddEnabled(false);
        Thread worker = new Thread(() -> {
            List<Annotation> annotations = null;
            String error = null;
            try {
                annotations = annotationService.listAnnotations(fishId);
            } catch (ClientAnnotationService.AnnotationException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "查询批注失败，请稍后重试";
            }
            List<Annotation> finalAnnotations = annotations;
            String finalError = error;
            String finalFishId = fishId;
            SwingUtilities.invokeLater(() -> {
                busy = false;
                setAddEnabled(true);
                // 仅当当前显示的仍是同一条鱼类时刷新，避免多客户端异步响应错位
                if (currentFish == null || !finalFishId.equals(currentFish.getId())) {
                    return;
                }
                listModel.clear();
                if (finalError != null) {
                    listModel.addElement("加载批注失败：" + finalError);
                } else if (finalAnnotations == null || finalAnnotations.isEmpty()) {
                    listModel.addElement("暂无批注");
                } else {
                    for (Annotation annotation : finalAnnotations) {
                        listModel.addElement(format(annotation));
                    }
                }
            });
        }, "fish-annotation-list-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private void addAnnotation() {
        if (currentFish == null) {
            DialogUtil.showValidationError(this, "请先选择一条鱼类资料");
            return;
        }
        String content = inputField.getText().trim();
        if (content.isEmpty()) {
            DialogUtil.showValidationError(this, "批注内容不能为空");
            return;
        }
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(this);
            return;
        }
        if (busy) {
            return;
        }
        String fishId = currentFish.getId();
        String nickname = nicknameSupplier == null ? "" : nicknameSupplier.get();
        busy = true;
        setAddEnabled(false);

        Thread worker = new Thread(() -> {
            String error = null;
            try {
                annotationService.addAnnotation(fishId, nickname, content);
            } catch (ClientAnnotationService.AnnotationException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "添加批注失败，请稍后重试";
            }
            String finalError = error;
            SwingUtilities.invokeLater(() -> {
                busy = false;
                setAddEnabled(true);
                if (finalError != null) {
                    DialogUtil.showCooperationFailed(AnnotationPanel.this, finalError);
                    return;
                }
                inputField.setText("");
                loadAnnotations(fishId);
            });
        }, "fish-annotation-add-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private void setAddEnabled(boolean enabled) {
        addButton.setEnabled(enabled);
        inputField.setEnabled(enabled);
    }

    private static String format(Annotation annotation) {
        String author = annotation.nickname().isEmpty() ? "匿名" : annotation.nickname();
        String time = annotation.createdAt().isEmpty() ? "" : " [" + annotation.createdAt() + "]";
        return author + time + "：" + annotation.content();
    }

    public Fish getCurrentFish() {
        return currentFish;
    }

    public JLabel getFishLabel() {
        return fishLabel;
    }

    public DefaultListModel<String> getListModel() {
        return listModel;
    }

    public JTextField getInputField() {
        return inputField;
    }

    public JButton getAddButton() {
        return addButton;
    }
}
