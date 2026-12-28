package com.fish.client.ui;

import com.fish.client.auth.SessionContext;
import com.fish.client.network.SocketClient;
import com.fish.client.service.LogClientService;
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
    private final JButton queryButton = new JButton("查询");
    private final JButton resetButton = new JButton("重置");
    private final JButton prevButton = new JButton("上一页");
    private final JButton nextButton = new JButton("下一页");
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

        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        add(createQueryPanel(), BorderLayout.NORTH);
        add(createLogPanel(), BorderLayout.CENTER);
        add(createPagePanel(), BorderLayout.SOUTH);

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
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(218, 225, 232)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        panel.add(new JLabel("日期（yyyy-MM-dd）："));
        dateField.setToolTipText("留空表示不限制日期");
        panel.add(dateField);
        panel.add(new JLabel("关键词："));
        keywordField.setToolTipText("留空表示不限制关键词");
        panel.add(keywordField);
        panel.add(new JLabel("每页："));
        panel.add(pageSizeCombo);
        panel.add(queryButton);
        panel.add(resetButton);
        return panel;
    }

    private JComponent createLogPanel() {
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logArea.setBackground(new Color(250, 252, 254));
        JScrollPane scroll = new JScrollPane(logArea);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(218, 225, 232)));
        return scroll;
    }

    private JPanel createPagePanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 0));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.add(prevButton);
        buttons.add(nextButton);
        panel.add(buttons, BorderLayout.WEST);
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
            pageInfoLabel.setForeground(new Color(186, 48, 48));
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
        }
        logArea.setCaretPosition(0);
        pageInfoLabel.setText("共 " + result.total() + " 条 · 第 "
                + currentPage + " / " + totalPages + " 页");
        pageInfoLabel.setForeground(new Color(95, 99, 104));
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
