package com.fish.client.ui.menu;

import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFileService;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 文件管理菜单：打开、保存、另存为、备份、恢复、导出当前结果、下载全部资料。
 *
 * <p>入口为自绘浅灰圆角胶囊按钮（“文件”文字 + 右侧竖线分隔，无图标），点击弹出分组的
 * {@link JPopupMenu}（纯文字菜单项）；保留原有全部公开接口与文件操作逻辑。</p>
 *
 * <p>所有网络与文件操作在后台线程执行，界面更新统一使用 SwingUtilities.invokeLater；
 * 操作成功后按当前条件重新 QUERY，并按规则维护未保存状态。</p>
 */
public class FileMenuBar extends JMenuBar {

    /** 客户端文件状态，用于显示在当前界面并决定退出时是否需要保存确认。 */
    public enum FileState {
        SAVED("已保存"),
        UNSAVED("有未保存修改"),
        SAVING("正在保存"),
        SAVE_FAILED("保存失败"),
        PROCESSING("处理中...");

        private final String label;

        FileState(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        /** 是否存在未保存的修改（保存失败也视作未保存，退出时仍需提示）。 */
        public boolean isDirty() {
            return this == UNSAVED || this == SAVE_FAILED;
        }
    }

    /** 菜单与主界面之间的最小交互契约，避免文件操作逻辑散落在 MainFrame 中。 */
    public interface Context {
        SocketClient getSocketClient();

        /** 当前表格中的查询结果，用于导出当前结果。 */
        List<Fish> getCurrentResult();

        Component getDialogParent();

        /** 更新界面上的文件状态提示文本。 */
        void setFileStatusText(String text);

        /** 文件操作成功后重新查询列表。 */
        void refreshAfterFileOperation();
    }

    private final Context context;
    private final JMenuItem openItem = new JMenuItem("打开");
    private final JMenuItem saveItem = new JMenuItem("保存");
    private final JMenuItem saveAsItem = new JMenuItem("另存为");
    private final JMenuItem backupItem = new JMenuItem("备份");
    private final JMenuItem restoreItem = new JMenuItem("恢复");
    private final JMenuItem exportCurrentItem = new JMenuItem("导出当前结果");
    private final JMenuItem downloadAllItem = new JMenuItem("下载全部资料");
    private final JPopupMenu filePopup = new JPopupMenu();
    private final FileMenuButton fileButton = new FileMenuButton();

    private final Supplier<String> sessionIdSupplier;
    private Predicate<String> permissionPredicate = permission -> true;

    private FileState fileState = FileState.SAVED;
    private String currentFileName = ClientFileService.DEFAULT_FILE;
    private boolean busy;
    private String lastBackupName = "";

    public FileMenuBar(Context context) {
        this(context, () -> "");
    }

    public FileMenuBar(Context context, Supplier<String> sessionIdSupplier) {
        this.context = context;
        this.sessionIdSupplier = sessionIdSupplier == null ? () -> "" : sessionIdSupplier;
        setBorderPainted(false);
        setOpaque(false);
        setBorder(new javax.swing.border.EmptyBorder(8, 22, 8, 22));

        UIStyle.styleMenuItem(openItem);
        UIStyle.styleMenuItem(saveItem);
        UIStyle.styleMenuItem(saveAsItem);
        UIStyle.styleMenuItem(backupItem);
        UIStyle.styleMenuItem(restoreItem);
        UIStyle.styleMenuItem(exportCurrentItem);
        UIStyle.styleMenuItem(downloadAllItem);

        filePopup.add(openItem);
        filePopup.add(saveItem);
        filePopup.add(saveAsItem);
        filePopup.addSeparator();
        filePopup.add(backupItem);
        filePopup.add(restoreItem);
        filePopup.addSeparator();
        filePopup.add(exportCurrentItem);
        filePopup.add(downloadAllItem);
        UIStyle.stylePopupMenu(filePopup);
        add(fileButton);
        fileButton.addActionListener(event -> showFilePopup());

        openItem.addActionListener(event -> openFile());
        saveItem.addActionListener(event -> saveFile());
        saveAsItem.addActionListener(event -> saveAsFile());
        backupItem.addActionListener(event -> backupFile());
        restoreItem.addActionListener(event -> restoreFile());
        exportCurrentItem.addActionListener(event -> exportCurrentResult());
        downloadAllItem.addActionListener(event -> downloadAllData());
    }

    /** 与主界面顶部浅色区域保持一体的菜单栏背景。 */
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(UIStyle.HERO_LIGHT);
            g2.fillRect(0, 0, w, h);
            g2.setColor(UIStyle.BORDER);
            g2.drawLine(0, h - 1, w, h - 1);
        } finally {
            g2.dispose();
        }
    }

    /** 在胶囊按钮正下方弹出分组的文件操作菜单。 */
    private void showFilePopup() {
        updateMenuEnabled();
        filePopup.show(fileButton, 0, fileButton.getHeight());
    }

    /** 供主界面 Ctrl+S 快捷键触发保存（未保存权限或忙碌时忽略）。 */
    public void triggerSave() {
        if (busy || !permissionPredicate.test("SAVE")) {
            return;
        }
        saveFile();
    }

    /**
     * 文件管理胶囊按钮：浅灰圆角背景、三条横线图标（≡）、加粗“文件”文字与右侧竖线分隔。
     * 通过 Java2D 自绘横线保证跨平台显示，重写 paintComponent 提供悬停/按下反馈。
     */
    private static class FileMenuButton extends JButton {
        private boolean hover;
        private boolean pressed;

        FileMenuButton() {
            super("文件");
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setFont(UIStyle.boldFont(UIStyle.FONT_SIZE_BODY));
            setForeground(UIStyle.HERO_START);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            Dimension buttonSize = new Dimension(118, 38);
            setPreferredSize(buttonSize);
            // JMenuBar 布局会按按钮最小/最大尺寸重新压缩自定义按钮，必须显式锁定尺寸
            setMinimumSize(buttonSize);
            setMaximumSize(buttonSize);
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent event) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent event) {
                    hover = false;
                    pressed = false;
                    repaint();
                }

                @Override
                public void mousePressed(java.awt.event.MouseEvent event) {
                    pressed = true;
                    repaint();
                }

                @Override
                public void mouseReleased(java.awt.event.MouseEvent event) {
                    pressed = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                Color bg = pressed ? UIStyle.color("#DCEBF3")
                        : (hover ? UIStyle.color("#F4F9FC") : UIStyle.CARD_BG);
                g2.setColor(bg);
                g2.fillRoundRect(0, 4, w - 10, h - 8, UIStyle.PILL_RADIUS, UIStyle.PILL_RADIUS);
                g2.setColor(UIStyle.BORDER);
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(0, 4, w - 10, h - 8, UIStyle.PILL_RADIUS, UIStyle.PILL_RADIUS);

                // 三条水平横线图标（≡）
                int iconX = 15;
                int iconY = h / 2 - 5;
                g2.setColor(UIStyle.HERO_START);
                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 3; i++) {
                    int y = iconY + i * 5;
                    g2.drawLine(iconX, y, iconX + 14, y);
                }

                // 加粗“文件”文字（垂直居中）
                g2.setFont(UIStyle.boldFont(UIStyle.FONT_SIZE_BODY));
                g2.setColor(UIStyle.HERO_START);
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString("文件", iconX + 22,
                        h / 2 - fm.getHeight() / 2 + fm.getAscent());

                // 右侧竖向分隔线
                g2.setColor(UIStyle.BORDER);
                g2.setStroke(new BasicStroke(1f));
                g2.drawLine(w - 4, 10, w - 4, h - 10);
            } finally {
                g2.dispose();
            }
        }
    }

    public FileState getFileState() {
        return fileState;
    }

    public boolean isDirty() {
        return fileState.isDirty();
    }

    public String getCurrentFileName() {
        return currentFileName;
    }

    /** CRUD 成功后由主界面调用，标记存在未保存修改。 */
    public void markUnsaved() {
        applyState(FileState.UNSAVED);
    }

    private void applyState(FileState state) {
        this.fileState = state;
        context.setFileStatusText(state.label());
    }

    /** 设置权限判断函数，与忙碌状态叠加控制各菜单项可用状态（不代替服务端权限校验）。 */
    public void applyPermissions(Predicate<String> permissionPredicate) {
        this.permissionPredicate = permissionPredicate == null
                ? permission -> true : permissionPredicate;
        updateMenuEnabled();
    }

    private void setMenuBusy(boolean busy) {
        this.busy = busy;
        updateMenuEnabled();
    }

    private void updateMenuEnabled() {
        Map<JMenuItem, String> items = new LinkedHashMap<>();
        items.put(openItem, "OPEN");
        items.put(saveItem, "SAVE");
        items.put(saveAsItem, "SAVE_AS");
        items.put(backupItem, "BACKUP");
        items.put(restoreItem, "RESTORE");
        items.put(exportCurrentItem, "EXPORT");
        items.put(downloadAllItem, "EXPORT");
        for (Map.Entry<JMenuItem, String> entry : items.entrySet()) {
            entry.getKey().setEnabled(!busy && permissionPredicate.test(entry.getValue()));
        }
    }

    private SocketClient requireConnectedClient() {
        SocketClient client = context.getSocketClient();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(context.getDialogParent());
            return null;
        }
        return client;
    }

    private void openFile() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        String fileName = DialogUtil.showFileNameInput(context.getDialogParent(),
                "打开文件", "请输入要打开的数据文件名（位于 data 目录）：", currentFileName);
        if (fileName == null) {
            return;
        }
        runFileOperation("打开", service -> service.open(fileName), result -> {
            String opened = result.fileName() == null ? fileName.trim() : result.fileName();
            currentFileName = opened;
            applyState(FileState.SAVED);
        });
    }

    private void saveFile() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        String fileName = currentFileName;
        runFileOperation("保存", service -> service.save(fileName), result -> {
            applyState(FileState.SAVED);
        }, true);
    }

    private void saveAsFile() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        String fileName = DialogUtil.showFileNameInput(context.getDialogParent(),
                "另存为", "请输入新的数据文件名（位于 data 目录）：", "fish_new.txt");
        if (fileName == null) {
            return;
        }
        String normalized = fileName.trim();
        if (normalized.equals(currentFileName)
                && !DialogUtil.showOverwriteConfirm(context.getDialogParent(), normalized)) {
            return;
        }
        runFileOperation("另存为", service -> service.saveAs(normalized), result -> {
            currentFileName = result.fileName() == null ? normalized : result.fileName();
            applyState(FileState.SAVED);
        });
    }

    private void backupFile() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        runFileOperation("备份", ClientFileService::backup, result -> {
            if (result.fileName() != null) {
                lastBackupName = result.fileName();
            }
            // 备份成功不清除未保存标记
        });
    }

    private void restoreFile() {
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        String fileName = DialogUtil.showFileNameInput(context.getDialogParent(),
                "恢复备份", "请输入备份文件名（位于 data/backup 目录）：", lastBackupName);
        if (fileName == null) {
            return;
        }
        runFileOperation("恢复", service -> service.restore(fileName), result -> {
            // 恢复只替换当前工作数据，显示未保存标记等待用户确认保存
            applyState(FileState.UNSAVED);
        });
    }

    private void exportCurrentResult() {
        if (busy) {
            return; // 防止导出过程中重复点击产生重复请求
        }
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        List<Fish> currentResult = context.getCurrentResult();
        String fileName = DialogUtil.showFileNameInput(context.getDialogParent(),
                "导出当前结果", "请输入导出文件名（位于 data/export 目录）：", "fish_query_result.txt");
        if (fileName == null) {
            return;
        }
        if (busy) {
            return;
        }
        runFileOperation("导出当前结果",
                service -> service.exportCurrentResult(fileName, currentResult),
                result -> { /* 导出成功不清除未保存标记 */ },
                false, StatusSpec.export(fileName));
    }

    private void downloadAllData() {
        if (busy) {
            return; // 防止下载过程中重复点击产生重复请求
        }
        SocketClient client = requireConnectedClient();
        if (client == null) {
            return;
        }
        String fileName = DialogUtil.showFileNameInput(context.getDialogParent(),
                "下载全部资料", "请输入导出文件名（位于 data/export 目录）：", "fish_all.txt");
        if (fileName == null) {
            return;
        }
        if (busy) {
            return;
        }
        runFileOperation("下载全部资料",
                service -> service.exportAllData(fileName),
                result -> { /* 导出成功不清除未保存标记 */ },
                false, StatusSpec.download(fileName));
    }

    /**
     * 导出/下载等非保存操作的状态文案配置，用于把“处理中”状态更新为明确结果
     * （成功含实际文件名、失败含原因、超时单独提示），且不改变未保存标记。
     */
    private static final class StatusSpec {
        private final String successPrefix;
        private final String failurePrefix;
        private final String timeoutText;
        private final String fallbackFileName;

        private StatusSpec(String successPrefix, String failurePrefix,
                           String timeoutText, String fallbackFileName) {
            this.successPrefix = successPrefix;
            this.failurePrefix = failurePrefix;
            this.timeoutText = timeoutText;
            this.fallbackFileName = fallbackFileName;
        }

        static StatusSpec export(String fileName) {
            return new StatusSpec("导出成功", "导出失败", "导出超时，请重试", fileName);
        }

        static StatusSpec download(String fileName) {
            return new StatusSpec("下载资料成功", "下载资料失败", "下载超时，请重试", fileName);
        }

        String successText(SocketClient.FileResult result) {
            String name = result == null ? null : result.fileName();
            if (name == null || name.isBlank()) {
                name = fallbackFileName;
            }
            return name == null || name.isBlank()
                    ? successPrefix : successPrefix + "：" + name.trim();
        }

        String failureText(String reason, boolean timeout) {
            if (timeout) {
                return timeoutText;
            }
            String text = reason == null || reason.isBlank() ? "" : reason.trim();
            if (text.isEmpty()) {
                return failurePrefix + "，请稍后重试";
            }
            return text.contains(failurePrefix) ? text : failurePrefix + "：" + text;
        }
    }

    /**
     * 统一后台执行文件操作：显示处理中状态 -> 发送请求 -> invokeLater 更新状态并提示 -> 成功后重新 QUERY。
     */
    private void runFileOperation(String action, FileTask task,
                                  java.util.function.Consumer<SocketClient.FileResult> onSuccess) {
        runFileOperation(action, task, onSuccess, false, null);
    }

    private void runFileOperation(String action, FileTask task,
                                  java.util.function.Consumer<SocketClient.FileResult> onSuccess,
                                  boolean saving) {
        runFileOperation(action, task, onSuccess, saving, null);
    }

    /**
     * 统一后台执行文件操作：显示处理中状态 -> 发送请求 -> invokeLater 更新状态并提示 -> 成功后重新 QUERY。
     *
     * <p>成功、失败、异常、超时四类分支都在 finally 中恢复菜单可用状态并离开“处理中”，
     * 避免导出/下载后按钮一直禁用或状态一直停留在“导出当前结果中...”。
     * {@code status} 用于导出、下载等需要把结果（含文件名/原因）展示到文件状态的操作；
     * 为 null 时操作结束后恢复真实的未保存状态。</p>
     */
    private void runFileOperation(String action, FileTask task,
                                  java.util.function.Consumer<SocketClient.FileResult> onSuccess,
                                  boolean saving, StatusSpec status) {
        SocketClient client = context.getSocketClient();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(context.getDialogParent());
            return;
        }
        setMenuBusy(true);
        if (saving) {
            applyState(FileState.SAVING);
        } else {
            context.setFileStatusText(action + "中...");
        }

        Thread worker = new Thread(() -> {
            SocketClient.FileResult result = null;
            ClientFileService.FileException fileException = null;
            String error = null;
            try {
                result = task.execute(new ClientFileService(client, sessionIdSupplier));
            } catch (ClientFileService.FileException e) {
                fileException = e;
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "网络连接异常，请稍后重试";
            }
            SocketClient.FileResult finalResult = result;
            ClientFileService.FileException finalFileException = fileException;
            String finalError = error;
            SwingUtilities.invokeLater(() -> {
                try {
                    if (finalError != null) {
                        // 操作失败：保留原有数据与未保存标记
                        if (saving) {
                            applyState(FileState.SAVE_FAILED);
                        } else if (status != null) {
                            context.setFileStatusText(status.failureText(
                                    finalError, finalFileException != null && finalFileException.isTimeout()));
                        } else {
                            applyState(fileState);
                        }
                        DialogUtil.showOperationFailed(context.getDialogParent(), finalError);
                        return;
                    }
                    onSuccess.accept(finalResult);
                    if (!saving) {
                        if (status != null) {
                            context.setFileStatusText(status.successText(finalResult));
                        } else {
                            applyState(fileState);
                        }
                    }
                    String message = finalResult.message() == null || finalResult.message().isBlank()
                            ? action + "成功" : finalResult.message();
                    DialogUtil.showOperationSuccess(context.getDialogParent(), message);
                    context.refreshAfterFileOperation();
                } finally {
                    // 无论成功、失败、异常或超时，均恢复菜单按钮并离开“处理中”状态
                    setMenuBusy(false);
                }
            });
        }, "fish-file-operation-thread");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * 退出前检查未保存状态：有修改时提示“当前有未保存的修改，是否保存？”。
     *
     * @param onProceed 允许关闭窗口时执行的回调（释放连接并 dispose）
     */
    public void confirmSaveBeforeExit(Runnable onProceed) {
        if (busy) {
            return; // 文件操作进行中，暂不退出
        }
        if (!isDirty()) {
            onProceed.run();
            return;
        }
        int choice = DialogUtil.showSaveBeforeExitConfirm(context.getDialogParent());
        if (choice == JOptionPane.NO_OPTION) {
            onProceed.run();
            return;
        }
        if (choice != JOptionPane.YES_OPTION) {
            return; // 取消或关闭对话框
        }

        SocketClient client = context.getSocketClient();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(context.getDialogParent());
            return;
        }
        String fileName = currentFileName;
        setMenuBusy(true);
        applyState(FileState.SAVING);
        Thread worker = new Thread(() -> {
            String error = null;
            try {
                new ClientFileService(client, sessionIdSupplier).save(fileName);
            } catch (ClientFileService.FileException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "保存失败，请稍后重试";
            }
            String finalError = error;
            SwingUtilities.invokeLater(() -> {
                setMenuBusy(false);
                if (finalError != null) {
                    applyState(FileState.SAVE_FAILED);
                    DialogUtil.showOperationFailed(context.getDialogParent(), finalError);
                    return;
                }
                applyState(FileState.SAVED);
                onProceed.run();
            });
        }, "fish-exit-save-thread");
        worker.setDaemon(true);
        worker.start();
    }

    @FunctionalInterface
    private interface FileTask {
        SocketClient.FileResult execute(ClientFileService service) throws ClientFileService.FileException;
    }
}
