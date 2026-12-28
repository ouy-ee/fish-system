package com.fish.client.ui.util;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.BasicLabelUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.plaf.basic.BasicTextFieldUI;
import javax.swing.DefaultListCellRenderer;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;

/**
 * 统一样式底座：集中定义配色、字体、圆角与内边距、按钮工厂、卡片边框、输入控件与表格渲染。
 *
 * <p>对应 docs/界面优化任务.md 第 4.1、4.2、10.1、10.10 节。所有组件均使用 Java2D 自绘
 * 或 Swing 基础 UI 定制，不引入第三方依赖；只负责视觉呈现，不触碰网络、服务与权限逻辑。</p>
 */
public final class UIStyle {

    // ------------------------------------------------------------------
    // 配色：深海蓝 + 青蓝辅助色，浅色工作区
    // ------------------------------------------------------------------
    public static final Color PRIMARY = color("#0E5A78");
    public static final Color PRIMARY_HOVER = color("#0B4862");
    public static final Color PRIMARY_PRESSED = color("#083649");
    public static final Color ACCENT = color("#1E8FA3");
    public static final Color ACCENT_SOFT = color("#E5F2F6");
    public static final Color ACCENT_BRIGHT = color("#7DD3E8");
    public static final Color PAGE_BG = color("#F2F6F9");
    public static final Color CARD_BG = color("#FFFFFF");
    public static final Color BORDER = color("#DCE6ED");
    public static final Color BORDER_SOFT = color("#E8EFF4");
    public static final Color TABLE_HEADER_BG = color("#EFF6FA");
    public static final Color TABLE_STRIPE_BG = color("#FAFCFE");
    public static final Color TEXT = color("#1B2A35");
    public static final Color TEXT_SECONDARY = color("#647480");
    public static final Color TEXT_ON_DARK = color("#F4FAFC");
    public static final Color TEXT_ON_DARK_MUTED = color("#B9CCD8");
    public static final Color HERO_START = color("#0A2B42");
    public static final Color HERO_END = color("#114D65");
    /** 浅色顶栏背景：清爽的浅蓝灰，与工作区自然衔接。 */
    public static final Color HERO_LIGHT = color("#E8F1F7");
    public static final Color HERO_CARD = new Color(255, 255, 255, 18);
    public static final Color HERO_CARD_BORDER = new Color(255, 255, 255, 38);
    public static final Color PILL_BG = color("#EEF3F6");
    public static final Color PILL_HOVER = color("#E2EAF0");
    public static final Color SUCCESS = color("#18794E");
    public static final Color SUCCESS_BRIGHT = color("#6FE0B0");
    public static final Color WARNING = color("#B7791F");
    public static final Color WARNING_BRIGHT = color("#F6C768");
    public static final Color DANGER = color("#B63A3A");
    public static final Color DANGER_HOVER = color("#9B2E2E");
    public static final Color DANGER_BRIGHT = color("#F4A3A3");
    public static final Color DISABLED_BG = color("#EDF1F4");
    public static final Color DISABLED_TEXT = color("#9AA8B4");
    public static final Color SELECTION_BG = color("#D8EDF5");

    public static final int CARD_RADIUS = 14;
    public static final int PILL_RADIUS = 11;
    public static final int CARD_PADDING = 16;
    public static final int COMPONENT_GAP = 12;
    public static final int ROW_HEIGHT = 34;
    public static final int FONT_SIZE_BODY = 13;
    public static final int FONT_SIZE_SECTION = 16;
    public static final int FONT_SIZE_TITLE = 22;

    private static final String FONT_FAMILY = resolveFontFamily();

    private UIStyle() {
    }

    public static Color color(String hex) {
        return new Color(Integer.parseInt(hex.substring(1), 16));
    }

    /** 按可用字体优先级选择适合中文界面的字体，避免默认逻辑字体在不同系统上风格不一致。 */
    private static String resolveFontFamily() {
        String[] preferred = {
                "Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC",
                "Noto Sans CJK SC", "Source Han Sans SC", "Segoe UI"
        };
        try {
            Set<String> installed = new HashSet<>();
            for (String name : GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getAvailableFontFamilyNames()) {
                installed.add(name);
            }
            for (String candidate : preferred) {
                if (installed.contains(candidate)) {
                    return candidate;
                }
            }
        } catch (RuntimeException ignored) {
            // 图形环境异常时退回到逻辑字体
        }
        return Font.SANS_SERIF;
    }

    public static Font font(int size, int style) {
        return new Font(FONT_FAMILY, style, size);
    }

    public static Font bodyFont() {
        return font(FONT_SIZE_BODY, Font.PLAIN);
    }

    public static Font boldFont(int size) {
        return font(size, Font.BOLD);
    }

    /** 全局默认样式：统一对话框、提示框与未单独定制的 Swing 组件。 */
    public static void installGlobalStyle() {
        try {
            UIManager.put("Label.font", bodyFont());
            UIManager.put("Label.foreground", TEXT);
            UIManager.put("Button.font", boldFont(FONT_SIZE_BODY));
            UIManager.put("ToggleButton.font", bodyFont());
            UIManager.put("TextField.font", bodyFont());
            UIManager.put("PasswordField.font", bodyFont());
            UIManager.put("TextArea.font", bodyFont());
            UIManager.put("TextPane.font", bodyFont());
            UIManager.put("ComboBox.font", bodyFont());
            UIManager.put("List.font", bodyFont());
            UIManager.put("Table.font", bodyFont());
            UIManager.put("TableHeader.font", boldFont(FONT_SIZE_BODY));
            UIManager.put("TabbedPane.font", boldFont(FONT_SIZE_BODY));
            UIManager.put("OptionPane.messageFont", bodyFont());
            UIManager.put("OptionPane.buttonFont", bodyFont());
            UIManager.put("OptionPane.background", CARD_BG);
            UIManager.put("OptionPane.messageForeground", TEXT);
            UIManager.put("Panel.background", PAGE_BG);
            UIManager.put("ComboBox.selectionBackground", ACCENT_SOFT);
            UIManager.put("ComboBox.selectionForeground", PRIMARY);
            UIManager.put("ComboBox.listBackground", CARD_BG);
            UIManager.put("List.selectionBackground", ACCENT_SOFT);
            UIManager.put("List.selectionForeground", PRIMARY);
            UIManager.put("Table.selectionBackground", SELECTION_BG);
            UIManager.put("Table.selectionForeground", TEXT);
            UIManager.put("Table.gridColor", BORDER_SOFT);
            UIManager.put("TableHeader.background", TABLE_HEADER_BG);
            UIManager.put("TableHeader.foreground", PRIMARY);
            UIManager.put("ScrollBar.width", 10);
            UIManager.put("swing.aatext", Boolean.TRUE);
        } catch (RuntimeException ignored) {
            // 无图形环境或 L&F 尚未初始化时忽略，组件自身仍会应用样式
        }
        // 按需求移除所有悬浮提示标签：全局禁用 Tooltip 气泡，界面不再弹出任何黄色提示框。
        ToolTipManager.sharedInstance().setEnabled(false);
    }

    // ------------------------------------------------------------------
    // 卡片、玻璃面板与基础标签
    // ------------------------------------------------------------------

    /** 圆角卡片。使用自绘圆角背景，避免 JPanel 方形底色在圆角外露出。 */
    public static class CardPanel extends JPanel {
        private final Color fill;
        private final Color stroke;
        private final int radius;

        public CardPanel(LayoutManager layout, Color fill, Color stroke, int radius) {
            super(layout);
            this.fill = fill;
            this.stroke = stroke;
            this.radius = radius;
            setOpaque(false);
            setBackground(fill);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                if (fill.getAlpha() > 0) {
                    g2.setColor(fill);
                    g2.fillRoundRect(0, 0, w - 1, h - 1, radius, radius);
                }
                if (stroke != null) {
                    g2.setColor(stroke);
                    g2.drawRoundRect(0, 0, w - 1, h - 1, radius, radius);
                }
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    public static JPanel card(LayoutManager layout) {
        return card(layout, CARD_PADDING);
    }

    public static JPanel card(LayoutManager layout, int padding) {
        return card(layout, padding, padding, padding, padding);
    }

    public static JPanel card(LayoutManager layout, int top, int left, int bottom, int right) {
        CardPanel panel = new CardPanel(layout, CARD_BG, BORDER, CARD_RADIUS);
        panel.setBorder(new EmptyBorder(top, left, bottom, right));
        return panel;
    }

    /** 深色顶栏上的半透明玻璃卡片。 */
    public static JPanel glass(LayoutManager layout, int top, int left, int bottom, int right) {
        CardPanel panel = new CardPanel(layout, HERO_CARD, HERO_CARD_BORDER, 12);
        panel.setBorder(new EmptyBorder(top, left, bottom, right));
        return panel;
    }

    public static JLabel captionLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(font(12, Font.BOLD));
        label.setForeground(TEXT_SECONDARY);
        return label;
    }

    public static JLabel sectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(boldFont(FONT_SIZE_SECTION));
        label.setForeground(TEXT);
        return label;
    }

    // ------------------------------------------------------------------
    // 边框与按钮
    // ------------------------------------------------------------------

    /** 卡片/面板描边：浅灰圆角边框 + 内边距。 */
    public static Border cardBorder() {
        return new CompoundBorder(new RoundedBorder(BORDER, CARD_RADIUS),
                new EmptyBorder(CARD_PADDING, CARD_PADDING, CARD_PADDING, CARD_PADDING));
    }

    /** 仅描边（不含内边距），用于需要自定义内边距的容器。 */
    public static Border lineBorder() {
        return new RoundedBorder(BORDER, CARD_RADIUS);
    }

    /** 主操作按钮：主色实心白字。 */
    public static JButton primaryButton(String text) {
        return styledButton(text, ButtonKind.PRIMARY, null);
    }

    public static JButton primaryButton(String text, IconKind icon) {
        return styledButton(text, ButtonKind.PRIMARY, icon);
    }

    /** 次操作按钮：浅灰底深字。 */
    public static JButton secondaryButton(String text) {
        return styledButton(text, ButtonKind.SECONDARY, null);
    }

    public static JButton secondaryButton(String text, IconKind icon) {
        return styledButton(text, ButtonKind.SECONDARY, icon);
    }

    /** 危险操作按钮：红色系。 */
    public static JButton dangerButton(String text) {
        return styledButton(text, ButtonKind.DANGER, null);
    }

    public static JButton dangerButton(String text, IconKind icon) {
        return styledButton(text, ButtonKind.DANGER, icon);
    }

    /** 工具栏胶囊按钮：浅灰圆角底。 */
    public static JButton toolbarButton(String text) {
        return styledButton(text, ButtonKind.TOOLBAR, null);
    }

    public static JButton toolbarButton(String text, IconKind icon) {
        return styledButton(text, ButtonKind.TOOLBAR, icon);
    }

    /** 深色顶栏上的白色主按钮。 */
    public static JButton lightButton(String text) {
        return styledButton(text, ButtonKind.LIGHT);
    }

    public static JButton lightButton(String text, IconKind icon) {
        return styledButton(text, ButtonKind.LIGHT, icon);
    }

    /** 深色顶栏上的描边按钮。 */
    public static JButton ghostButton(String text) {
        return styledButton(text, ButtonKind.GHOST);
    }

    public static JButton ghostButton(String text, IconKind icon) {
        return styledButton(text, ButtonKind.GHOST, icon);
    }

    public static JButton styledButton(String text, ButtonKind kind) {
        return styledButton(text, kind, null);
    }

    public static JButton styledButton(String text, ButtonKind kind, IconKind icon) {
        JButton button = new JButton(text);
        applyButtonStyle(button, kind);
        if (icon != null) {
            ButtonState state = new ButtonState(kind);
            button.setIcon(icon(icon, state.iconColor()));
            button.setDisabledIcon(icon(icon, state.disabledIconColor()));
            button.setIconTextGap(8);
        }
        return button;
    }

    /**
     * 为任意已有 AbstractButton 统一应用主/次/危险/胶囊样式（不改变按钮类型与监听器）。
     *
     * <p>关键点：圆角背景必须在文字之前绘制。Swing 的绘制顺序是
     * {@code paintComponent（画文字/图标）→ paintBorder（画边框）}，若用 Border 填充实心背景
     * 会把文字盖住，因此改用自定义 ButtonUI，在 {@code super.paint} 之前先填圆角底，
     * 再交还 BasicButtonUI 绘制文字与图标；Border 仅承担内边距。</p>
     */
    public static void applyButtonStyle(AbstractButton button, ButtonKind kind) {
        ButtonState state = new ButtonState(kind);
        button.setUI(new RoundedButtonUI(state));
        button.setFont(boldFont(FONT_SIZE_BODY));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setOpaque(false);
        button.setFocusPainted(false);
        button.setRolloverEnabled(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(new EmptyBorder(8, 15, 8, 15));
        button.addMouseListener(state);
        button.setForeground(state.normalForeground());
    }

    // ------------------------------------------------------------------
    // 输入框、组合框
    // ------------------------------------------------------------------

    /** 统一输入框样式：正文体、深字、浅灰描边与内边距。 */
    public static void styleText(JTextField field) {
        styleText(field, FONT_SIZE_BODY, 8);
    }

    public static void styleText(JTextField field, int fontSize, int paddingY) {
        field.setUI(new BasicTextFieldUI());
        field.setFont(font(fontSize, Font.PLAIN));
        field.setForeground(TEXT);
        field.setBackground(CARD_BG);
        field.setCaretColor(PRIMARY);
        field.setSelectionColor(SELECTION_BG);
        field.setSelectedTextColor(TEXT);
        field.setMargin(new Insets(0, 0, 0, 0));
        field.setBorder(new CompoundBorder(
                new FocusBorder(BORDER, PRIMARY, 9),
                new EmptyBorder(paddingY, 11, paddingY, 11)));
        field.setOpaque(true);
        installFocusRepaint(field, field);
    }

    /** 组合输入框容器：与 styleText 一致的圆角描边，用于容纳内嵌按钮（如密码眼睛）。 */
    public static void styleInputGroup(JComponent group) {
        styleInputGroup(group, null, 8);
    }

    public static void styleInputGroup(JComponent group, JComponent focusTarget, int paddingY) {
        group.setBackground(CARD_BG);
        group.setOpaque(true);
        group.setBorder(new CompoundBorder(
                new FocusTargetBorder(focusTarget, BORDER, PRIMARY, 10),
                new EmptyBorder(paddingY, 12, paddingY, 3)));
        if (focusTarget != null) {
            focusTarget.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent event) {
                    group.repaint();
                }

                @Override
                public void focusLost(FocusEvent event) {
                    group.repaint();
                }
            });
        }
    }

    /** 嵌入式文本框：取消自身边框，交由外层组合容器承载圆角描边。 */
    public static void styleEmbeddedText(JTextField field) {
        field.setUI(new BasicTextFieldUI());
        field.setFont(bodyFont());
        field.setForeground(TEXT);
        field.setCaretColor(PRIMARY);
        field.setSelectionColor(SELECTION_BG);
        field.setSelectedTextColor(TEXT);
        field.setMargin(new Insets(0, 0, 0, 0));
        field.setBorder(null);
        field.setOpaque(false);
        field.setBackground(CARD_BG);
    }

    /** 统一多行文本区域样式。 */
    public static void styleTextArea(JTextArea area) {
        area.setFont(bodyFont());
        area.setForeground(TEXT);
        area.setBackground(CARD_BG);
        area.setCaretColor(PRIMARY);
        area.setSelectionColor(SELECTION_BG);
        area.setSelectedTextColor(TEXT);
        area.setBorder(new EmptyBorder(10, 12, 10, 12));
    }

    /** 统一组合框样式。 */
    public static void styleCombo(JComboBox<?> combo) {
        combo.setUI(new OceanComboBoxUI());
        combo.setOpaque(false);
        combo.setFont(bodyFont());
        combo.setForeground(TEXT);
        combo.setBackground(CARD_BG);
        combo.setBorder(new EmptyBorder(5, 0, 5, 0));
        combo.setMaximumRowCount(12);
        combo.setRenderer(new ComboRenderer());
        combo.setFocusable(true);
        combo.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                combo.repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                combo.repaint();
            }
        });
        if (combo.isEditable()) {
            styleComboEditor(combo);
        }
    }

    /** 可编辑组合框的输入区域统一为无边框、透明底，避免与控件外描边叠加。 */
    public static void styleComboEditor(JComboBox<?> combo) {
        if (combo.getEditor() == null) {
            return;
        }
        Component editor = combo.getEditor().getEditorComponent();
        if (editor instanceof JTextField field) {
            field.setUI(new BasicTextFieldUI());
            field.setFont(bodyFont());
            field.setForeground(TEXT);
            field.setCaretColor(PRIMARY);
            field.setSelectionColor(SELECTION_BG);
            field.setSelectedTextColor(TEXT);
            field.setOpaque(false);
            field.setBackground(CARD_BG);
            field.setBorder(new EmptyBorder(0, 10, 0, 2));
        }
    }

    // ------------------------------------------------------------------
    // 滚动条、列表、表格、标签页
    // ------------------------------------------------------------------

    /** 统一滚动区域：浅灰圆角边框、透明轨道与细圆角滑块。 */
    public static void styleScrollPane(JScrollPane scroll) {
        scroll.setBorder(new RoundedBorder(BORDER, 12));
        scroll.setBackground(CARD_BG);
        scroll.getViewport().setBackground(CARD_BG);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        styleScrollBar(scroll.getVerticalScrollBar(), true);
        styleScrollBar(scroll.getHorizontalScrollBar(), false);
    }

    private static void styleScrollBar(JScrollBar bar, boolean vertical) {
        bar.setUI(new OceanScrollBarUI());
        bar.setOpaque(false);
        bar.setUnitIncrement(18);
        bar.setBlockIncrement(90);
        bar.setPreferredSize(new Dimension(10, 10));
    }

    /** 统一列表样式：固定行高、留白渲染、柔和选中底色。 */
    public static void styleList(JList<?> list) {
        list.setFont(bodyFont());
        list.setForeground(TEXT);
        list.setBackground(CARD_BG);
        list.setSelectionBackground(ACCENT_SOFT);
        list.setSelectionForeground(PRIMARY);
        list.setFixedCellHeight(40);
        list.setCellRenderer(new ListRenderer());
        list.setBorder(new EmptyBorder(4, 4, 4, 4));
    }

    /** 统一表格样式：行高、浅蓝表头、隔行底色、选中高亮、单元格垂直居中与内边距。 */
    public static void styleTable(JTable table) {
        table.setRowHeight(ROW_HEIGHT);
        table.setFont(bodyFont());
        table.setForeground(TEXT);
        table.setBackground(CARD_BG);
        table.setGridColor(BORDER_SOFT);
        table.setShowGrid(false);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFillsViewportHeight(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        table.setSelectionBackground(SELECTION_BG);
        table.setSelectionForeground(TEXT);
        table.setDefaultRenderer(Object.class, new AlternatingRenderer());
        table.getTableHeader().setDefaultRenderer(new HeaderRenderer());
        table.getTableHeader().setFont(boldFont(FONT_SIZE_BODY));
        table.getTableHeader().setBackground(TABLE_HEADER_BG);
        table.getTableHeader().setForeground(PRIMARY);
        table.getTableHeader().setPreferredSize(new Dimension(10, 38));
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setOpaque(true);
    }

    /** 统一标签页样式：柔和药丸选中态与充足留白。 */
    public static void styleTabbedPane(JTabbedPane tabs) {
        tabs.setFont(boldFont(FONT_SIZE_BODY));
        tabs.setForeground(TEXT_SECONDARY);
        tabs.setBackground(CARD_BG);
        tabs.setOpaque(true);
        tabs.setBorder(UIStyle.lineBorder());
        tabs.setUI(new BasicTabbedPaneUI() {
            @Override
            protected void paintTabBackground(Graphics g, int tabPlacement, int tabIndex,
                                              int x, int y, int w, int h, boolean isSelected) {
                if (!isSelected) {
                    return;
                }
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(ACCENT_SOFT);
                    g2.fillRoundRect(x + 6, y + 7, w - 12, h - 14, 20, 20);
                } finally {
                    g2.dispose();
                }
            }

            @Override
            protected void paintTabBorder(Graphics g, int tabPlacement, int tabIndex,
                                          int x, int y, int w, int h, boolean isSelected) {
                // 选中态由柔和药丸背景表达
            }

            @Override
            protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
                // 内容区由外层圆角边框统一描绘
            }

            @Override
            protected void paintText(Graphics g, int tabPlacement, Font font, FontMetrics metrics,
                                     int tabIndex, String title, Rectangle textRect, boolean isSelected) {
                Font f = isSelected ? boldFont(FONT_SIZE_BODY) : bodyFont();
                g.setFont(f);
                g.setColor(isSelected ? PRIMARY : TEXT_SECONDARY);
                FontMetrics fm = g.getFontMetrics(f);
                int baseline = textRect.y + fm.getAscent()
                        + (textRect.height - fm.getHeight()) / 2;
                g.drawString(title, textRect.x, baseline);
            }

            @Override
            protected void paintFocusIndicator(Graphics g, int tabPlacement, Rectangle[] rects,
                                               int tabIndex, Rectangle iconRect, Rectangle textRect,
                                               boolean isSelected) {
                // 不使用传统虚线焦点框
            }

            @Override
            protected Insets getContentBorderInsets(int tabPlacement) {
                return new Insets(0, 0, 0, 0);
            }

            @Override
            protected int calculateTabHeight(int tabPlacement, int tabIndex, int fontHeight) {
                return 46;
            }

            @Override
            protected int calculateTabWidth(int tabPlacement, int tabIndex, FontMetrics metrics) {
                return super.calculateTabWidth(tabPlacement, tabIndex, metrics) + 30;
            }
        });
    }

    /** 统一下拉菜单样式：白色圆角面板与柔和内边距、浅灰分隔线。 */
    public static void stylePopupMenu(JPopupMenu popup) {
        popup.setBorder(new CompoundBorder(new RoundedBorder(BORDER, 10),
                new EmptyBorder(6, 6, 6, 6)));
        popup.setBackground(CARD_BG);
        for (Component comp : popup.getComponents()) {
            if (comp instanceof JSeparator separator) {
                separator.setForeground(BORDER);
                separator.setBorder(new EmptyBorder(5, 6, 5, 6));
            }
        }
    }

    /** 统一菜单项样式（纯文字）：正文体、充足内边距与浅蓝悬停高亮。 */
    public static void styleMenuItem(JMenuItem item) {
        styleMenuItem(item, null);
    }

    /** 统一菜单项样式：正文体、充足内边距、图标间距与浅蓝悬停高亮。 */
    public static void styleMenuItem(JMenuItem item, Icon icon) {
        item.setFont(bodyFont());
        item.setForeground(TEXT);
        item.setIcon(icon);
        item.setIconTextGap(12);
        item.setBorderPainted(false);
        item.setBorder(new EmptyBorder(8, 12, 8, 12));
        item.setBackground(CARD_BG);
        item.setOpaque(true);
        item.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                if (item.isEnabled()) {
                    item.setBackground(TABLE_HEADER_BG);
                    item.setForeground(PRIMARY);
                }
            }

            @Override
            public void mouseExited(MouseEvent event) {
                item.setBackground(CARD_BG);
                item.setForeground(TEXT);
            }
        });
    }

    // ------------------------------------------------------------------
    // 图标与品牌元素
    // ------------------------------------------------------------------

    /** 应用图标：主色渐变圆角方块 + 白色鱼形，用于窗口标题栏与品牌标识。 */
    public static BufferedImage appIconImage(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = image.createGraphics();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            GradientPaint paint = new GradientPaint(0, 0, color("#0C3C57"),
                    size, size, color("#1D91A5"));
            g2.setPaint(paint);
            double radius = size * 0.30;
            g2.fill(new RoundRectangle2D.Double(0, 0, size, size, radius, radius));

            // 水波纹，增加图标的海洋主题层次
            g2.setColor(new Color(255, 255, 255, 35));
            g2.setStroke(new BasicStroke(Math.max(1f, size * 0.035f), BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
            Path2D.Double wave = new Path2D.Double();
            wave.moveTo(size * 0.14, size * 0.76);
            wave.curveTo(size * 0.30, size * 0.64, size * 0.42, size * 0.86, size * 0.58, size * 0.74);
            wave.curveTo(size * 0.72, size * 0.64, size * 0.82, size * 0.80, size * 0.90, size * 0.70);
            g2.draw(wave);

            drawFish(g2, size * 0.50, size * 0.44, size * 0.050, Color.WHITE, size * 0.02f);

            // 顶部高光
            g2.setColor(new Color(255, 255, 255, 20));
            g2.fill(new Ellipse2D.Double(-size * 0.18, -size * 0.30, size * 0.80, size * 0.75));
        } finally {
            g2.dispose();
        }
        return image;
    }

    /** 应用图标 JLabel，用于登录页与主界面品牌位。 */
    public static JLabel appLogo(int size) {
        JLabel label = new JLabel(new ImageIcon(appIconImage(size)));
        label.setHorizontalAlignment(SwingConstants.CENTER);
        label.setVerticalAlignment(SwingConstants.CENTER);
        label.setBorder(new EmptyBorder(0, 0, 0, 0));
        return label;
    }

    public static Image appIcon(int size) {
        return new ImageIcon(appIconImage(size)).getImage();
    }

    /** 自绘鱼形；scale 约为图标宽度的 1/20。 */
    private static void drawFish(Graphics2D g2, double cx, double cy, double scale,
                                 Color color, float strokeWidth) {
        double s = scale;
        Path2D.Double body = new Path2D.Double();
        body.moveTo(cx - 9 * s, cy);
        body.curveTo(cx - 3 * s, cy - 6.4 * s, cx + 4.4 * s, cy - 5.2 * s, cx + 8.2 * s, cy);
        body.curveTo(cx + 4.4 * s, cy + 5.2 * s, cx - 3 * s, cy + 6.4 * s, cx - 9 * s, cy);
        body.closePath();

        Path2D.Double tail = new Path2D.Double();
        tail.moveTo(cx + 7 * s, cy);
        tail.lineTo(cx + 13.2 * s, cy - 5.2 * s);
        tail.lineTo(cx + 13.2 * s, cy + 5.2 * s);
        tail.closePath();

        g2.setColor(color);
        g2.fill(body);
        g2.fill(tail);
        g2.setStroke(new BasicStroke(Math.max(1f, strokeWidth), BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g2.draw(body);
        g2.draw(tail);

        // 眼睛用主色镂空，避免白色鱼形过于生硬
        g2.setColor(color.equals(Color.WHITE) ? new Color(14, 90, 120)
                : new Color(color.getRed(), color.getGreen(), color.getBlue(), 0));
        g2.fill(new Ellipse2D.Double(cx - 4.2 * s, cy - 1.5 * s, 2.6 * s, 2.6 * s));
    }

    /** 眼睛图标：visible=true 为睁眼（密码可见），false 为闭眼带斜杠（密码隐藏）。 */
    public static Icon eyeIcon(boolean visible) {
        return new EyeIcon(visible);
    }

    /** 取显示名的首字（用于圆形头像徽章），空值返回 "?"。 */
    public static String initial(String text) {
        return text == null || text.isBlank() ? "?" : text.trim().substring(0, 1).toUpperCase();
    }

    /** 圆形头像徽章：深海蓝底白字，显示用户名首字。 */
    public static JLabel avatarBadge(String text) {
        JLabel label = new JLabel(initial(text), SwingConstants.CENTER);
        label.setPreferredSize(new Dimension(36, 36));
        label.setFont(boldFont(15));
        label.setForeground(CARD_BG);
        label.setOpaque(false);
        label.setHorizontalAlignment(SwingConstants.CENTER);
        label.setVerticalAlignment(SwingConstants.CENTER);
        label.setUI(new BadgeLabelUI(PRIMARY, null, true));
        return label;
    }

    /** 深色顶栏头像：白色圆底 + 主色首字，在深色背景上保持清晰识别度。 */
    public static JLabel avatarBadgeDark(String text) {
        JLabel label = new JLabel(initial(text), SwingConstants.CENTER);
        label.setPreferredSize(new Dimension(36, 36));
        label.setFont(boldFont(15));
        label.setForeground(PRIMARY);
        label.setOpaque(false);
        label.setHorizontalAlignment(SwingConstants.CENTER);
        label.setVerticalAlignment(SwingConstants.CENTER);
        label.setUI(new BadgeLabelUI(CARD_BG, null, true));
        return label;
    }

    /** 角色胶囊徽章：ADMIN 用主色浅底，其它角色用中性浅灰底。 */
    public static void styleRoleBadge(JLabel label, boolean admin) {
        label.setFont(boldFont(12));
        label.setForeground(admin ? PRIMARY : TEXT_SECONDARY);
        label.setOpaque(false);
        label.setBorder(new EmptyBorder(3, 10, 3, 10));
        label.setUI(new BadgeLabelUI(
                admin ? color("#E0EEF8") : PILL_BG,
                admin ? color("#BAD8EC") : BORDER, false));
    }

    /** 深色顶栏角色胶囊：半透明白底白字。 */
    public static void styleRoleBadgeOnDark(JLabel label) {
        label.setFont(boldFont(11));
        label.setForeground(TEXT_ON_DARK);
        label.setOpaque(false);
        label.setBorder(new EmptyBorder(2, 9, 2, 9));
        label.setUI(new BadgeLabelUI(new Color(255, 255, 255, 30),
                new Color(255, 255, 255, 70), false));
    }

    /** 状态圆点：语义色实心小圆，用于状态卡片前标识。 */
    public static JLabel statusDot(Color color) {
        JLabel dot = new JLabel();
        dot.setPreferredSize(new Dimension(9, 9));
        dot.setOpaque(false);
        dot.setUI(new BadgeLabelUI(color, null, true));
        return dot;
    }

    /** 线路图标工厂；颜色由调用方指定，便于深浅背景复用同一套图形。 */
    public static Icon icon(IconKind kind, Color color) {
        return icon(kind, color, 16);
    }

    public static Icon icon(IconKind kind, Color color, int size) {
        return new LineIcon(kind, color, size);
    }

    // ------------------------------------------------------------------
    // 内部组件实现
    // ------------------------------------------------------------------

    /** 按钮类别。 */
    public enum ButtonKind {
        PRIMARY, SECONDARY, DANGER, TOOLBAR, LIGHT, GHOST
    }

    /** 线条图标类型。 */
    public enum IconKind {
        REFRESH, LOGOUT, SEARCH, CLEAR, PLUS, EDIT, TRASH, VIEW, SEND,
        COMMENT, COMPARE, PREV, NEXT, RESET, LIST, CHAT, NOTE, LOGS,
        FISH, SERVER, LOCK, USER
    }

    /**
     * 眼睛图标：用 Java2D 自绘，跨平台一致。
     * visible=true 睁眼（密码可见），false 闭眼带斜杠（密码隐藏）。
     */
    static class EyeIcon implements Icon {
        private final boolean visible;
        private static final int SIZE = 20;

        EyeIcon(boolean visible) {
            this.visible = visible;
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.translate(x, y);
                g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Color color = c != null && c.isEnabled() ? TEXT_SECONDARY : DISABLED_TEXT;
                g2.setColor(color);

                Path2D.Double outline = new Path2D.Double();
                outline.moveTo(2, 10);
                outline.quadTo(10, 1.5, 18, 10);
                outline.quadTo(10, 18.5, 2, 10);
                outline.closePath();
                g2.draw(outline);

                if (visible) {
                    g2.fill(new Ellipse2D.Double(7.2, 6.2, 5.6, 5.6));
                    g2.setColor(CARD_BG);
                    g2.fill(new Ellipse2D.Double(8.2, 7.2, 1.6, 1.6));
                } else {
                    g2.setColor(DANGER);
                    g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(new Line2D.Double(3.5, 16.5, 16.5, 3.5));
                }
            } finally {
                g2.dispose();
            }
        }
    }

    /** 16×16 线条图标：统一圆角线帽与 1.6px 线宽，绘制在固定坐标系后按需缩放。 */
    private static final class LineIcon implements Icon {
        private final IconKind kind;
        private final Color color;
        private final int size;

        LineIcon(IconKind kind, Color color, int size) {
            this.kind = kind;
            this.color = color;
            this.size = size;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.translate(x, y);
                double scale = size / 16.0;
                g2.scale(scale, scale);
                g2.setColor(color);
                g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                paintShape(g2);
            } finally {
                g2.dispose();
            }
        }

        private void paintShape(Graphics2D g2) {
            switch (kind) {
                case REFRESH, RESET -> {
                    g2.draw(new Arc2D.Double(3, 3, 10, 10, 40, 285, Arc2D.OPEN));
                    Path2D.Double arrow = new Path2D.Double();
                    arrow.moveTo(11.2, 2.2);
                    arrow.lineTo(13.5, 4.2);
                    arrow.lineTo(11.1, 5.6);
                    g2.draw(arrow);
                }
                case LOGOUT -> {
                    g2.draw(new RoundRectangle2D.Double(2.5, 3, 6.5, 10, 2, 2));
                    g2.draw(new Line2D.Double(7.5, 8, 14, 8));
                    g2.draw(new Line2D.Double(11.3, 5.3, 14, 8));
                    g2.draw(new Line2D.Double(11.3, 10.7, 14, 8));
                }
                case SEARCH -> {
                    g2.draw(new Ellipse2D.Double(2.5, 2.5, 8.8, 8.8));
                    g2.draw(new Line2D.Double(10.2, 10.2, 13.8, 13.8));
                }
                case CLEAR -> {
                    g2.draw(new Line2D.Double(4.2, 4.2, 11.8, 11.8));
                    g2.draw(new Line2D.Double(11.8, 4.2, 4.2, 11.8));
                }
                case PLUS -> {
                    g2.draw(new Line2D.Double(8, 3, 8, 13));
                    g2.draw(new Line2D.Double(3, 8, 13, 8));
                }
                case EDIT -> {
                    Path2D.Double pencil = new Path2D.Double();
                    pencil.moveTo(3.2, 12.8);
                    pencil.lineTo(4.2, 9.4);
                    pencil.lineTo(10.8, 2.8);
                    pencil.lineTo(13.2, 5.2);
                    pencil.lineTo(6.6, 11.8);
                    pencil.closePath();
                    g2.draw(pencil);
                    g2.draw(new Line2D.Double(9.4, 4.2, 11.8, 6.6));
                }
                case TRASH -> {
                    g2.draw(new Line2D.Double(2.8, 4.5, 13.2, 4.5));
                    g2.draw(new Line2D.Double(6.2, 4.5, 6.8, 2.7));
                    g2.draw(new Line2D.Double(9.8, 4.5, 9.2, 2.7));
                    g2.draw(new Line2D.Double(7, 2.7, 9, 2.7));
                    Path2D.Double bin = new Path2D.Double();
                    bin.moveTo(4.2, 4.8);
                    bin.lineTo(4.9, 13.2);
                    bin.lineTo(11.1, 13.2);
                    bin.lineTo(11.8, 4.8);
                    g2.draw(bin);
                    g2.draw(new Line2D.Double(6.8, 7, 7.1, 11));
                    g2.draw(new Line2D.Double(9.2, 7, 8.9, 11));
                }
                case VIEW -> {
                    Path2D.Double outline = new Path2D.Double();
                    outline.moveTo(1.7, 8);
                    outline.quadTo(8, 1.8, 14.3, 8);
                    outline.quadTo(8, 14.2, 1.7, 8);
                    outline.closePath();
                    g2.draw(outline);
                    g2.fill(new Ellipse2D.Double(6.2, 6.2, 3.6, 3.6));
                }
                case SEND -> {
                    Path2D.Double plane = new Path2D.Double();
                    plane.moveTo(2.2, 7.2);
                    plane.lineTo(13.8, 2.2);
                    plane.lineTo(10.6, 13.6);
                    plane.lineTo(7.4, 8.8);
                    plane.closePath();
                    g2.draw(plane);
                    g2.draw(new Line2D.Double(7.4, 8.8, 13.8, 2.2));
                }
                case COMMENT -> {
                    Path2D.Double bubble = new Path2D.Double();
                    bubble.moveTo(2.4, 3.2);
                    bubble.lineTo(13.6, 3.2);
                    bubble.lineTo(13.6, 10.4);
                    bubble.lineTo(7.6, 10.4);
                    bubble.lineTo(4.4, 13.2);
                    bubble.lineTo(4.8, 10.4);
                    bubble.lineTo(2.4, 10.4);
                    bubble.closePath();
                    g2.draw(bubble);
                    g2.draw(new Line2D.Double(5, 6, 11, 6));
                }
                case COMPARE -> {
                    g2.draw(new RoundRectangle2D.Double(2.2, 3, 4.2, 10, 1.4, 1.4));
                    g2.draw(new RoundRectangle2D.Double(9.6, 3, 4.2, 10, 1.4, 1.4));
                }
                case PREV -> {
                    g2.draw(new Line2D.Double(10, 3.5, 5.5, 8));
                    g2.draw(new Line2D.Double(5.5, 8, 10, 12.5));
                }
                case NEXT -> {
                    g2.draw(new Line2D.Double(6, 3.5, 10.5, 8));
                    g2.draw(new Line2D.Double(10.5, 8, 6, 12.5));
                }
                case LIST -> {
                    for (int i = 0; i < 3; i++) {
                        int yy = 4 + i * 4;
                        g2.draw(new Ellipse2D.Double(2.4, yy - 0.7, 1.4, 1.4));
                        g2.draw(new Line2D.Double(5.5, yy, 13.2, yy));
                    }
                }
                case CHAT -> {
                    Path2D.Double bubble = new Path2D.Double();
                    bubble.moveTo(2.4, 3.8);
                    bubble.lineTo(13.6, 3.8);
                    bubble.lineTo(13.6, 10.2);
                    bubble.lineTo(8, 10.2);
                    bubble.lineTo(5.2, 12.8);
                    bubble.lineTo(5.4, 10.2);
                    bubble.lineTo(2.4, 10.2);
                    bubble.closePath();
                    g2.draw(bubble);
                }
                case NOTE -> {
                    g2.draw(new RoundRectangle2D.Double(3, 2.6, 10, 11, 1.6, 1.6));
                    g2.draw(new Line2D.Double(5.2, 5.8, 10.8, 5.8));
                    g2.draw(new Line2D.Double(5.2, 8.2, 10.8, 8.2));
                    g2.draw(new Line2D.Double(5.2, 10.6, 9, 10.6));
                }
                case LOGS -> {
                    g2.draw(new RoundRectangle2D.Double(2.6, 2.6, 10.8, 10.8, 1.5, 1.5));
                    g2.draw(new Line2D.Double(5.2, 5.2, 5.2, 10.8));
                    g2.draw(new Line2D.Double(7.2, 7, 11, 7));
                    g2.draw(new Line2D.Double(7.2, 9.6, 11, 9.6));
                }
                case FISH -> drawFish(g2, 8, 8, 0.75, color, 1.3f);
                case SERVER -> {
                    g2.draw(new RoundRectangle2D.Double(2.4, 2.8, 11.2, 4.2, 1.2, 1.2));
                    g2.draw(new RoundRectangle2D.Double(2.4, 9, 11.2, 4.2, 1.2, 1.2));
                    g2.draw(new Ellipse2D.Double(4, 4.3, 1.2, 1.2));
                    g2.draw(new Ellipse2D.Double(4, 10.5, 1.2, 1.2));
                }
                case LOCK -> {
                    g2.draw(new RoundRectangle2D.Double(3.2, 6.8, 9.6, 6.6, 1.6, 1.6));
                    g2.draw(new Arc2D.Double(5, 2.8, 6, 7.2, 0, 180, Arc2D.OPEN));
                }
                case USER -> {
                    g2.draw(new Ellipse2D.Double(5.4, 2.8, 5.2, 5.2));
                    g2.draw(new Arc2D.Double(2.6, 8.2, 10.8, 8, 0, 180, Arc2D.OPEN));
                }
            }
        }
    }

    /** 徽章标签 UI：先填充圆/圆角胶囊背景，再绘制文字。 */
    private static class BadgeLabelUI extends BasicLabelUI {
        private final Color fill;
        private final Color stroke;
        private final boolean circle;

        BadgeLabelUI(Color fill, Color stroke, boolean circle) {
            this.fill = fill;
            this.stroke = stroke;
            this.circle = circle;
        }

        @Override
        public void paint(Graphics g, JComponent c) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = c.getWidth();
                int h = c.getHeight();
                if (circle) {
                    int d = Math.min(w, h);
                    g2.setColor(fill);
                    g2.fillOval(0, 0, d, d);
                } else {
                    int arc = Math.min(h, 18);
                    g2.setColor(fill);
                    g2.fillRoundRect(0, 0, w, h, arc, arc);
                    if (stroke != null) {
                        g2.setColor(stroke);
                        g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                    }
                }
            } finally {
                g2.dispose();
            }
            super.paint(g, c);
        }
    }

    /** 圆角矩形描边，兼容性优于依赖特定 L&F 的 LineBorder。 */
    static class RoundedBorder implements Border {
        private final Color color;
        private final int radius;

        RoundedBorder(Color color, int radius) {
            this.color = color;
            this.radius = radius;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.drawRoundRect(x, y, width - 1, height - 1, radius, radius);
            } finally {
                g2.dispose();
            }
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(1, 1, 1, 1);
        }

        @Override
        public boolean isBorderOpaque() {
            return false;
        }
    }

    /** 输入框焦点描边：普通浅灰，获得焦点时切换为主色。 */
    private static class FocusBorder implements Border {
        private final Color normal;
        private final Color focused;
        private final int radius;

        FocusBorder(Color normal, Color focused, int radius) {
            this.normal = normal;
            this.focused = focused;
            this.radius = radius;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(c.hasFocus() ? focused : normal);
                g2.drawRoundRect(x, y, width - 1, height - 1, radius, radius);
            } finally {
                g2.dispose();
            }
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(1, 1, 1, 1);
        }

        @Override
        public boolean isBorderOpaque() {
            return false;
        }
    }

    /** 组合输入容器焦点描边：由内部目标输入框的焦点状态驱动。 */
    private static class FocusTargetBorder implements Border {
        private final JComponent target;
        private final Color normal;
        private final Color focused;
        private final int radius;

        FocusTargetBorder(JComponent target, Color normal, Color focused, int radius) {
            this.target = target;
            this.normal = normal;
            this.focused = focused;
            this.radius = radius;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            boolean active = target != null && target.hasFocus();
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(active ? focused : normal);
                g2.drawRoundRect(x, y, width - 1, height - 1, radius, radius);
            } finally {
                g2.dispose();
            }
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(1, 1, 1, 1);
        }

        @Override
        public boolean isBorderOpaque() {
            return false;
        }
    }

    private static void installFocusRepaint(JComponent target, JComponent repaintTarget) {
        target.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                repaintTarget.repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                repaintTarget.repaint();
            }
        });
    }

    /**
     * 按钮交互状态：维护悬停/按下态并计算各态背景与前景色，同时作为 MouseListener 触发重绘。
     */
    static class ButtonState extends MouseAdapter {
        private final ButtonKind kind;
        private final int radius;
        private boolean hover;
        private boolean pressed;

        ButtonState(ButtonKind kind) {
            this.kind = kind;
            this.radius = kind == ButtonKind.TOOLBAR ? PILL_RADIUS
                    : (kind == ButtonKind.GHOST ? 10 : 9);
        }

        int radius() {
            return radius;
        }

        Color normalForeground() {
            return switch (kind) {
                case PRIMARY, DANGER, GHOST -> CARD_BG;
                case SECONDARY, TOOLBAR -> TEXT;
                case LIGHT -> PRIMARY;
            };
        }

        Color disabledForeground() {
            return switch (kind) {
                case GHOST, LIGHT -> new Color(255, 255, 255, 125);
                default -> DISABLED_TEXT;
            };
        }

        Color iconColor() {
            return switch (kind) {
                case PRIMARY, DANGER, GHOST -> CARD_BG;
                case SECONDARY, TOOLBAR -> TEXT_SECONDARY;
                case LIGHT -> PRIMARY;
            };
        }

        Color disabledIconColor() {
            return switch (kind) {
                case GHOST, LIGHT -> new Color(255, 255, 255, 125);
                default -> DISABLED_TEXT;
            };
        }

        Color outline() {
            if (kind == ButtonKind.GHOST) {
                return new Color(255, 255, 255, 70);
            }
            if (kind == ButtonKind.LIGHT) {
                return BORDER;
            }
            return null;
        }

        Color background(AbstractButton button) {
            if (!button.isEnabled()) {
                return switch (kind) {
                    case GHOST -> new Color(255, 255, 255, 18);
                    case LIGHT -> new Color(255, 255, 255, 70);
                    default -> DISABLED_BG;
                };
            }
            if (pressed) {
                return switch (kind) {
                    case PRIMARY -> PRIMARY_PRESSED;
                    case DANGER -> DANGER_HOVER;
                    case SECONDARY, TOOLBAR -> PILL_HOVER;
                    case LIGHT -> color("#D9EAF1");
                    case GHOST -> new Color(255, 255, 255, 45);
                };
            }
            if (hover) {
                return switch (kind) {
                    case PRIMARY -> PRIMARY_HOVER;
                    case DANGER -> DANGER_HOVER;
                    case SECONDARY, TOOLBAR -> PILL_HOVER;
                    case LIGHT -> color("#F0F7FA");
                    case GHOST -> new Color(255, 255, 255, 30);
                };
            }
            return switch (kind) {
                case PRIMARY -> PRIMARY;
                case DANGER -> DANGER;
                case SECONDARY, TOOLBAR -> PILL_BG;
                case LIGHT -> CARD_BG;
                case GHOST -> new Color(255, 255, 255, 0);
            };
        }

        @Override
        public void mouseEntered(MouseEvent event) {
            hover = true;
            event.getComponent().repaint();
        }

        @Override
        public void mouseExited(MouseEvent event) {
            hover = false;
            pressed = false;
            event.getComponent().repaint();
        }

        @Override
        public void mousePressed(MouseEvent event) {
            pressed = true;
            event.getComponent().repaint();
        }

        @Override
        public void mouseReleased(MouseEvent event) {
            pressed = false;
            event.getComponent().repaint();
        }
    }

    /**
     * 圆角按钮 UI：先填充圆角背景，再调用 BasicButtonUI 绘制文字与图标，
     * 保证文字始终位于背景之上；前景色按启用/禁用态同步设置。
     */
    private static class RoundedButtonUI extends BasicButtonUI {
        private final ButtonState state;

        RoundedButtonUI(ButtonState state) {
            this.state = state;
        }

        @Override
        public void paint(Graphics g, JComponent c) {
            AbstractButton button = (AbstractButton) c;
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(state.background(button));
                g2.fillRoundRect(0, 0, c.getWidth(), c.getHeight(), state.radius(), state.radius());
                Color outline = state.outline();
                if (outline != null && button.isEnabled()) {
                    g2.setColor(outline);
                    g2.drawRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1,
                            state.radius(), state.radius());
                }
            } finally {
                g2.dispose();
            }
            button.setForeground(button.isEnabled()
                    ? state.normalForeground() : state.disabledForeground());
            super.paint(g, c);
        }
    }

    /** 表格隔行交替底色渲染器（选中高亮由 JTable 委托前景色/背景色处理）。 */
    private static class AlternatingRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            Component component = super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            setVerticalAlignment(SwingConstants.CENTER);
            setBorder(new EmptyBorder(2, 10, 2, 10));
            if (!isSelected) {
                setBackground(row % 2 == 0 ? CARD_BG : TABLE_STRIPE_BG);
                setForeground(TEXT);
            }
            return component;
        }
    }

    /** 表头浅蓝底加粗渲染器。 */
    private static class HeaderRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            Component component = super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            setHorizontalAlignment(SwingConstants.LEFT);
            setVerticalAlignment(SwingConstants.CENTER);
            setBackground(TABLE_HEADER_BG);
            setForeground(PRIMARY);
            setFont(boldFont(FONT_SIZE_BODY));
            setBorder(new EmptyBorder(4, 10, 4, 10));
            return component;
        }
    }

    /** 列表渲染器：统一留白、隔行浅底与选中态。 */
    private static class ListRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus);
            label.setFont(bodyFont());
            label.setBorder(new EmptyBorder(6, 12, 6, 12));
            label.setVerticalAlignment(SwingConstants.CENTER);
            String text = value == null ? "" : value.toString();
            boolean placeHolder = text.startsWith("暂无批注") || text.startsWith("正在加载")
                    || text.startsWith("请先连接") || text.startsWith("加载批注失败");
            if (isSelected) {
                label.setBackground(ACCENT_SOFT);
                label.setForeground(PRIMARY);
            } else if (placeHolder) {
                label.setBackground(CARD_BG);
                label.setForeground(TEXT_SECONDARY);
            } else {
                label.setBackground(index % 2 == 0 ? CARD_BG : TABLE_STRIPE_BG);
                label.setForeground(TEXT);
            }
            return label;
        }
    }

    /** 组合框渲染器：与表格一致的留白、字体与选中底色。 */
    private static class ComboRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus);
            label.setFont(bodyFont());
            label.setBorder(new EmptyBorder(6, 10, 6, 10));
            label.setVerticalAlignment(SwingConstants.CENTER);
            // 仅下拉列表内的选中项(index >= 0)高亮；当前显示值保持白底深字，
            // 避免聚焦时框内出现浅蓝填充与蓝色文字。
            if (index >= 0 && isSelected) {
                label.setBackground(ACCENT_SOFT);
                label.setForeground(PRIMARY);
            } else {
                label.setBackground(CARD_BG);
                label.setForeground(TEXT);
            }
            return label;
        }
    }

    /** 自绘下拉箭头，替代系统默认的立体箭头按钮。 */
    private static class ChevronButton extends JButton {
        private final JComboBox<?> combo;

        ChevronButton(JComboBox<?> combo) {
            this.combo = combo;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFocusable(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setRolloverEnabled(false);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(30, 26);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color color = combo.isEnabled()
                        ? (combo.hasFocus() ? PRIMARY : TEXT_SECONDARY) : DISABLED_TEXT;
                g2.setColor(color);
                g2.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int cx = getWidth() / 2;
                int cy = getHeight() / 2;
                Path2D.Double chevron = new Path2D.Double();
                chevron.moveTo(cx - 4, cy - 2);
                chevron.lineTo(cx, cy + 2);
                chevron.lineTo(cx + 4, cy - 2);
                g2.draw(chevron);
            } finally {
                g2.dispose();
            }
        }
    }

    /** 组合框 UI：圆角白底、聚焦主色描边与自绘箭头。 */
    private static class OceanComboBoxUI extends BasicComboBoxUI {
        @Override
        protected JButton createArrowButton() {
            return new ChevronButton(comboBox);
        }

        @Override
        protected javax.swing.plaf.basic.ComboPopup createPopup() {
            return new BasicComboPopup(comboBox) {
                {
                    setBackground(CARD_BG);
                    setBorder(new CompoundBorder(new RoundedBorder(BORDER, 10),
                            new EmptyBorder(4, 4, 4, 4)));
                }

                @Override
                protected JScrollPane createScroller() {
                    JScrollPane scroller = super.createScroller();
                    scroller.setBorder(BorderFactory.createEmptyBorder());
                    scroller.getViewport().setBackground(CARD_BG);
                    return scroller;
                }
            };
        }

        @Override
        public void paint(Graphics g, JComponent c) {
            JComboBox<?> combo = (JComboBox<?>) c;
            int w = c.getWidth();
            int h = c.getHeight();
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color background = c.isEnabled() ? CARD_BG : DISABLED_BG;
                g2.setColor(background);
                g2.fillRoundRect(0, 0, w, h, 10, 10);
            } finally {
                g2.dispose();
            }
            super.paint(g, c);
            // 边框在内容与渲染器之后绘制，保证四边（尤其下边框）完整闭合，不被底色覆盖
            Graphics2D borderG = (Graphics2D) g.create();
            try {
                borderG.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                borderG.setStroke(new BasicStroke(1f));
                Color border = combo.isFocusOwner() ? PRIMARY
                        : (c.isEnabled() ? BORDER : DISABLED_BG);
                borderG.setColor(border);
                borderG.draw(new java.awt.geom.RoundRectangle2D.Float(
                        0.5f, 0.5f, w - 1f, h - 1f, 10f, 10f));
            } finally {
                borderG.dispose();
            }
        }

        @Override
        public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
            // 圆角背景由 paint 统一绘制
        }

        /**
         * 当前显示值始终白底深字：JDK 默认实现在聚焦时会用 List.selectionBackground
         * 覆盖渲染器底色，导致输入框内出现浅蓝填充；此处绕开该着色，仅由外框表达焦点。
         */
        @Override
        public void paintCurrentValue(Graphics g, Rectangle bounds, boolean hasFocus) {
            javax.swing.ListCellRenderer<Object> renderer = comboBox.getRenderer();
            if (renderer == null) {
                return;
            }
            Component c = renderer.getListCellRendererComponent(
                    listBox, comboBox.getSelectedItem(), -1, false, false);
            c.setFont(comboBox.getFont());
            c.setForeground(comboBox.isEnabled() ? TEXT : DISABLED_TEXT);
            c.setBackground(comboBox.isEnabled() ? CARD_BG : DISABLED_BG);
            boolean shouldValidate = c instanceof JPanel;
            int x = bounds.x, y = bounds.y, w = bounds.width, h = bounds.height;
            if (padding != null) {
                x += padding.left;
                y += padding.top;
                w -= padding.left + padding.right;
                h -= padding.top + padding.bottom;
            }
            currentValuePane.paintComponent(g, c, comboBox, x, y, w, h, shouldValidate);
        }
    }

    /** 现代细滚动条：无箭头按钮、透明轨道与圆角滑块。 */
    private static class OceanScrollBarUI extends BasicScrollBarUI {
        private static final Color THUMB = color("#C8D6E0");
        private static final Color THUMB_HOVER = color("#A8BDCB");

        @Override
        protected JButton createDecreaseButton(int orientation) {
            return zeroButton();
        }

        @Override
        protected JButton createIncreaseButton(int orientation) {
            return zeroButton();
        }

        private JButton zeroButton() {
            JButton button = new JButton();
            button.setPreferredSize(new Dimension(0, 0));
            button.setMinimumSize(new Dimension(0, 0));
            button.setMaximumSize(new Dimension(0, 0));
            button.setBorder(BorderFactory.createEmptyBorder());
            button.setFocusable(false);
            button.setOpaque(false);
            return button;
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, Rectangle trackBounds) {
            // 透明轨道，让内容区域更干净
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty() || !c.isEnabled()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean active = isDragging || isThumbRollover();
                g2.setColor(active ? THUMB_HOVER : THUMB);
                if (r.width < r.height) {
                    g2.fillRoundRect(r.x + 2, r.y + 2, Math.max(4, r.width - 4),
                            Math.max(6, r.height - 4), 8, 8);
                } else {
                    g2.fillRoundRect(r.x + 2, r.y + 2, Math.max(6, r.width - 4),
                            Math.max(4, r.height - 4), 8, 8);
                }
            } finally {
                g2.dispose();
            }
        }

        @Override
        public Dimension getPreferredSize(JComponent c) {
            return new Dimension(10, 10);
        }
    }
}
