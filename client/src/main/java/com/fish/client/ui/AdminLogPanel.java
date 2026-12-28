package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.network.SocketClient;
import com.fish.client.service.LogClientService;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;

import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Supplier;

/**
 * 管理员服务器日志查看面板：支持按日期和关键词查询、分页浏览。
 *
 * <p>只有 ADMIN 才可调用 VIEW_LOGS，权限由服务器校验；本面板仅在管理员主界面中显示。</p>
 */
public class AdminLogPanel extends JPanel {

    private final JTextField dateField = new JTextField(12);
    private final JTextField keywordField = new JTextField(14);
    private final JComboBox<Integer> pageSizeCombo = new JComboBox<>(new Integer[]{20, 50, 100, 200});
    private final JButton queryButton = UIStyle.primaryButton("查询");
    private final JButton resetButton = UIStyle.secondaryButton("重置");
    private final JButton prevButton = UIStyle.secondaryButton("上一页");
    private final JButton nextButton = UIStyle.secondaryButton("下一页");
    private final JLabel pageInfoLabel = new JLabel("共 0 条 · 第 1 / 1 页", SwingConstants.CENTER);
    private final JTextArea logArea = new JTextArea();

    private final Supplier<SocketClient> socketClientSupplier;
    private final SessionContext session;
    private final LogClientService logService;

    private int currentPage = 1;
    private int totalPages = 1;
    private boolean busy;

    public AdminLogPanel(Supplier<SocketClient> socketClientSupplier, SessionContext session) {
        this.socketClientSupplier = socketClientSupplier;
        this.session = session;
        this.logService = new LogClientService(socketClientSupplier, session::getSessionId);
        pageSizeCombo.setSelectedItem(LogClientService.DEFAULT_PAGE_SIZE);
        UIStyle.styleCombo(pageSizeCombo);

        setLayout(new BorderLayout(0, 14));
        setBackground(UIStyle.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        add(createQueryPanel(), BorderLayout.NORTH);

        JPanel logCard = UIStyle.card(new BorderLayout(0, 10), 14, 16, 12, 16);
        logCard.add(createLogPanel(), BorderLayout.CENTER);
        logCard.add(createPagePanel(), BorderLayout.SOUTH);
        add(logCard, BorderLayout.CENTER);

        queryButton.addActionListener(event -> {
            currentPage = 1;
            queryLogs();
        });
        resetButton.addActionListener(event -> {
            dateField.setText("");
            keywordField.setText("");
            pageSizeCombo.setSelectedItem(LogClientService.DEFAULT_PAGE_SIZE);
            currentPage = 1;
            queryLogs();
        });
        prevButton.addActionListener(event -> {
            if (currentPage > 1) {
                currentPage--;
                queryLogs();
            }
        });
        nextButton.addActionListener(event -> {
            if (currentPage < totalPages) {
                currentPage++;
                queryLogs();
            }
        });
        keywordField.addActionListener(event -> {
            currentPage = 1;
            queryLogs();
        });
    }

    private JPanel createQueryPanel() {
        JPanel panel = UIStyle.card(new BorderLayout(0, 12), 16, 18, 16, 18);
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setOpaque(false);
        JLabel title = new JLabel("服务器日志");
        title.setFont(UIStyle.boldFont(UIStyle.FONT_SIZE_SECTION));
        title.setForeground(UIStyle.TEXT);
        header.add(title);
        panel.add(header, BorderLayout.NORTH);

        UIStyle.styleText(dateField);
        UIStyle.styleText(keywordField);
        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        addFilterGroup(fields, 0, "日期（yyyy-MM-dd）", dateField, 0.9);
        addFilterGroup(fields, 1, "关键词", keywordField, 1.2);
        addFilterGroup(fields, 2, "每页条数", pageSizeCombo, 0.35);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.setBorder(BorderFactory.createEmptyBorder(22, 8, 0, 0));
        actions.add(queryButton);
        actions.add(resetButton);
        GridBagConstraints actionConstraints = new GridBagConstraints();
        actionConstraints.gridx = 3;
        actionConstraints.gridy = 0;
        actionConstraints.weightx = 0;
        actionConstraints.fill = GridBagConstraints.HORIZONTAL;
        actionConstraints.anchor = GridBagConstraints.SOUTH;
        fields.add(actions, actionConstraints);
        panel.add(fields, BorderLayout.CENTER);
        return panel;
    }

    private void addFilterGroup(JPanel panel, int x, String labelText,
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

    private JComponent createLogPanel() {
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setForeground(UIStyle.TEXT);
        logArea.setBackground(UIStyle.TABLE_STRIPE_BG);
        logArea.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JScrollPane scroll = new JScrollPane(logArea);
        UIStyle.styleScrollPane(scroll);
        return scroll;
    }

    private JPanel createPagePanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 0));
        panel.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(prevButton);
        buttons.add(nextButton);
        panel.add(buttons, BorderLayout.WEST);
        pageInfoLabel.setFont(UIStyle.font(12, Font.BOLD));
        pageInfoLabel.setForeground(UIStyle.TEXT_SECONDARY);
        panel.add(pageInfoLabel, BorderLayout.CENTER);
        return panel;
    }

    /** 首次显示或手动刷新时调用。 */
    public void queryLogs() {
        String date = dateField.getText().trim();
        if (!date.isEmpty()) {
            try {
                LocalDate.parse(date);
            } catch (DateTimeParseException e) {
                DialogUtil.showValidationError(this, "日期格式必须为 yyyy-MM-dd");
                return;
            }
        }
        String keyword = keywordField.getText().trim();
        int pageSize = (Integer) pageSizeCombo.getSelectedItem();
        int page = Math.max(1, currentPage);
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(this);
            return;
        }
        if (busy) {
            return;
        }
        busy = true;
        setQueryButtonsEnabled(false);
        pageInfoLabel.setText("查询中...");

        Thread worker = new Thread(() -> {
            LogClientService.LogPage result = null;
            String error = null;
            try {
                result = logService.queryLogs(date, keyword, page, pageSize);
            } catch (LogClientService.LogException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "日志查询失败，请稍后重试";
            }
            LogClientService.LogPage finalResult = result;
            String finalError = error;
            SwingUtilities.invokeLater(() -> applyResult(finalResult, finalError));
        }, "fish-log-query-thread");
        worker.setDaemon(true);
        worker.start();
    }

    private void applyResult(LogClientService.LogPage result, String error) {
        busy = false;
        setQueryButtonsEnabled(true);
        if (error != null) {
            pageInfoLabel.setText("查询失败：" + error);
            pageInfoLabel.setForeground(UIStyle.DANGER);
            DialogUtil.showOperationFailed(this, error);
            return;
        }
        totalPages = result.totalPages();
        currentPage = result.page();
        List<String> records = result.records();
        if (records.isEmpty()) {
            logArea.setText("没有符合条件的日志记录");
        } else {
            logArea.setText(String.join("\n", records));
            applyLevelHighlights();
        }
        logArea.setCaretPosition(0);
        pageInfoLabel.setText("共 " + result.total() + " 条 · 第 "
                + currentPage + " / " + totalPages + " 页");
        pageInfoLabel.setForeground(UIStyle.TEXT_SECONDARY);
    }

    /** 按 INFO/WARN/ERROR 级别为日志行添加浅色背景高亮，便于快速定位异常。 */
    private void applyLevelHighlights() {
        javax.swing.text.Highlighter highlighter = logArea.getHighlighter();
        highlighter.removeAllHighlights();
        String text = logArea.getText();
        int lineStart = 0;
        int index = 0;
        while (index <= text.length()) {
            int lineEnd = text.indexOf('\n', index);
            if (lineEnd < 0) {
                lineEnd = text.length();
            }
            String line = text.substring(index, lineEnd);
            javax.swing.text.Highlighter.HighlightPainter painter = null;
            if (line.contains(" ERROR ")) {
                painter = new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(
                        UIStyle.color("#FDECEC"));
            } else if (line.contains(" WARN ")) {
                painter = new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(
                        UIStyle.color("#FFF4E0"));
            }
            if (painter != null) {
                try {
                    highlighter.addHighlight(lineStart, lineEnd, painter);
                } catch (javax.swing.text.BadLocationException ignored) {
                    // 行区间越界时跳过该行高亮
                }
            }
            lineStart = lineEnd + 1;
            if (lineEnd == text.length()) {
                break;
            }
            index = lineEnd + 1;
        }
    }

    private void setQueryButtonsEnabled(boolean enabled) {
        queryButton.setEnabled(enabled);
        resetButton.setEnabled(enabled);
        prevButton.setEnabled(enabled && currentPage > 1);
        nextButton.setEnabled(enabled && currentPage < totalPages);
    }

    public JTextField getDateField() {
        return dateField;
    }

    public JTextField getKeywordField() {
        return keywordField;
    }

    public JComboBox<Integer> getPageSizeCombo() {
        return pageSizeCombo;
    }

    public JTextArea getLogArea() {
        return logArea;
    }

    public JLabel getPageInfoLabel() {
        return pageInfoLabel;
    }

    public JButton getQueryButton() {
        return queryButton;
    }

    public JButton getPrevButton() {
        return prevButton;
    }

    public JButton getNextButton() {
        return nextButton;
    }
}
