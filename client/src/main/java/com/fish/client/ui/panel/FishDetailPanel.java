package com.fish.client.ui.panel;

import com.fish.client.model.FishDetail;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.ImageLoader;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URI;
import java.util.function.Consumer;

/**
 * 鱼类详情面板：展示 Fish 的八个字段、来源链接、图片，并提供批注与对比入口。
 *
 * <p>图片优先使用 GET_DETAIL 响应中的服务器受控相对路径 imagePath；未提供时按安全 fishId
 * 受控加载 images/{id}.jpg。图片不存在、格式不支持或加载失败时显示
 * “暂无图片或图片加载失败”，不影响其他字段展示，也不会导致客户端崩溃。</p>
 */
public class FishDetailPanel extends JPanel {

    private static final String[] FIELD_LABELS = {
            "编号", "中文名", "学名", "所属科", "生境", "最大体长(cm)", "来源链接", "描述"
    };

    private final JLabel fishTitleLabel = new JLabel("未选择鱼类资料");
    private final JLabel imageLabel = new JLabel(ImageLoader.PLACEHOLDER, SwingConstants.CENTER);
    private final JTextArea detailArea = new JTextArea();
    private final JLabel sourceLinkLabel = new JLabel("来源链接：");
    private final JButton annotationButton = UIStyle.primaryButton("查看批注");
    private final JButton compareButton = UIStyle.secondaryButton("加入对比");

    private Fish currentFish;
    private Consumer<Fish> onOpenAnnotation;
    private Consumer<Fish> onAddToCompare;

    public FishDetailPanel() {
        setLayout(new BorderLayout());
        setBackground(UIStyle.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        JPanel card = UIStyle.card(new BorderLayout(0, 14), 18, 22, 16, 22);
        card.add(createTitlePanel(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(14, 10));
        body.setOpaque(false);
        body.add(createImagePanel(), BorderLayout.WEST);
        JPanel right = new JPanel(new BorderLayout(0, 10));
        right.setOpaque(false);
        right.add(createDetailPanel(), BorderLayout.CENTER);
        right.add(createSourceLinkPanel(), BorderLayout.SOUTH);
        body.add(right, BorderLayout.CENTER);
        card.add(body, BorderLayout.CENTER);
        card.add(createButtonPanel(), BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);

        annotationButton.addActionListener(event -> {
            if (currentFish != null && onOpenAnnotation != null) {
                onOpenAnnotation.accept(currentFish);
            }
        });
        compareButton.addActionListener(event -> {
            if (currentFish != null && onAddToCompare != null) {
                onAddToCompare.accept(currentFish);
            }
        });
    }

    private JPanel createTitlePanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panel.setOpaque(false);
        fishTitleLabel.setFont(UIStyle.boldFont(19));
        fishTitleLabel.setForeground(UIStyle.TEXT);
        panel.add(fishTitleLabel);
        return panel;
    }

    private JPanel createImagePanel() {
        JPanel panel = UIStyle.card(new BorderLayout(4, 4), 12, 12, 12, 12);
        panel.setBackground(UIStyle.TABLE_STRIPE_BG);
        imageLabel.setPreferredSize(new Dimension(250, 206));
        imageLabel.setForeground(UIStyle.TEXT_SECONDARY);
        imageLabel.setVerticalTextPosition(SwingConstants.BOTTOM);
        imageLabel.setHorizontalTextPosition(SwingConstants.CENTER);
        panel.add(imageLabel, BorderLayout.CENTER);
        return panel;
    }

    private JComponent createDetailPanel() {
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        UIStyle.styleTextArea(detailArea);
        detailArea.setBackground(UIStyle.TABLE_STRIPE_BG);
        JScrollPane scroll = new JScrollPane(detailArea);
        UIStyle.styleScrollPane(scroll);
        return scroll;
    }

    private JPanel createSourceLinkPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setOpaque(false);
        sourceLinkLabel.setForeground(UIStyle.PRIMARY);
        sourceLinkLabel.setFont(UIStyle.font(12, Font.PLAIN));
        sourceLinkLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        sourceLinkLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                openSourceLink();
            }
        });
        panel.add(sourceLinkLabel);
        return panel;
    }

    private void openSourceLink() {
        String url = sourceLinkLabel.getClientProperty("url") == null
                ? "" : String.valueOf(sourceLinkLabel.getClientProperty("url"));
        if (!url.matches("(?i)^https?://.+")) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ignored) {
            // 浏览器打开失败不影响详情展示
        }
    }

    private JPanel createButtonPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        panel.setOpaque(false);
        panel.add(annotationButton);
        panel.add(compareButton);
        return panel;
    }

    /** 显示指定鱼类的详情与图片；fish 为 null 时清空。图片按受控 fishId 兜底加载。 */
    public void setFish(Fish fish) {
        this.currentFish = fish;
        annotationButton.setEnabled(fish != null);
        compareButton.setEnabled(fish != null);
        if (fish == null) {
            fishTitleLabel.setText("未选择鱼类资料");
            detailArea.setText("");
            sourceLinkLabel.setText("来源链接：");
            sourceLinkLabel.putClientProperty("url", "");
            imageLabel.setIcon(null);
            imageLabel.setText(ImageLoader.PLACEHOLDER);
            return;
        }
        String name = nullToEmpty(fish.getNameCn());
        fishTitleLabel.setText(name.isEmpty() ? fish.getId() : name + "（" + fish.getId() + "）");
        detailArea.setText(formatFields(fish));
        detailArea.setCaretPosition(0);
        updateSourceLink(fish.getSourceRef());
        loadImage(fish.getId(), null);
    }

    /** 使用 GET_DETAIL 返回的详情与服务器受控 imagePath 更新界面。 */
    public void setDetail(FishDetail detail) {
        if (detail == null) {
            setFish(null);
            return;
        }
        setFish(detail.fish());
        if (!detail.hasImage()) {
            // docs/API.md：imagePath 为 null 时客户端显示“暂无图片”
            applyImage(null);
            return;
        }
        loadImage(detail.fish().getId(), detail.imagePath());
    }

    private void updateSourceLink(String sourceRef) {
        String url = sourceRef == null ? "" : sourceRef.trim();
        sourceLinkLabel.putClientProperty("url", url);
        if (url.isEmpty()) {
            sourceLinkLabel.setText("来源链接：未知");
            sourceLinkLabel.setForeground(UIStyle.TEXT_SECONDARY);
        } else {
            sourceLinkLabel.setText("来源链接：" + url + (url.matches("(?i)^https?://.+") ? "（点击打开）" : ""));
            sourceLinkLabel.setForeground(UIStyle.PRIMARY);
        }
    }

    private void loadImage(String fishId, String imagePath) {
        ImageIcon icon = null;
        try {
            // 优先使用服务器返回的受控相对路径；未提供时按安全 fishId 兜底
            icon = imagePath == null
                    ? ImageLoader.load(fishId, 240, 180)
                    : ImageLoader.loadByPath(imagePath, 240, 180);
        } catch (RuntimeException ignored) {
            // 图片加载异常统一显示占位提示
        }
        applyImage(icon);
    }

    private void applyImage(ImageIcon icon) {
        if (icon == null) {
            imageLabel.setIcon(null);
            imageLabel.setText(ImageLoader.PLACEHOLDER);
        } else {
            imageLabel.setIcon(icon);
            imageLabel.setText("");
        }
    }

    private static String formatFields(Fish fish) {
        String[] values = {
                nullToEmpty(fish.getId()),
                nullToEmpty(fish.getNameCn()),
                nullToEmpty(fish.getScientificName()),
                nullToEmpty(fish.getFamily()),
                nullToEmpty(fish.getHabitat()),
                fish.getMaxLengthCm() == null
                        ? com.fish.client.ui.model.FishTableModel.UNKNOWN_LENGTH
                        : String.valueOf(fish.getMaxLengthCm()),
                nullToEmpty(fish.getSourceRef()),
                nullToEmpty(fish.getDescription())
        };
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < FIELD_LABELS.length; i++) {
            builder.append(FIELD_LABELS[i]).append("：").append(values[i]).append("\n");
        }
        return builder.toString();
    }

    private static String nullToEmpty(String value) {
        return value == null || value.isBlank() ? "未知" : value;
    }

    public void setOnOpenAnnotation(Consumer<Fish> onOpenAnnotation) {
        this.onOpenAnnotation = onOpenAnnotation;
    }

    public void setOnAddToCompare(Consumer<Fish> onAddToCompare) {
        this.onAddToCompare = onAddToCompare;
    }

    public Fish getCurrentFish() {
        return currentFish;
    }

    public JLabel getFishTitleLabel() {
        return fishTitleLabel;
    }

    public JLabel getImageLabel() {
        return imageLabel;
    }

    public JTextArea getDetailArea() {
        return detailArea;
    }

    public JButton getAnnotationButton() {
        return annotationButton;
    }

    public JButton getCompareButton() {
        return compareButton;
    }
}
