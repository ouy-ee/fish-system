package com.fish.client.ui;

import com.fish.client.model.FishDetail;
import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientFishService;
import com.fish.client.ui.panel.FishDetailPanel;
import com.fish.client.ui.util.UIStyle;
import com.fish.common.model.Fish;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 鱼类详情弹窗：以模态对话框展示鱼类全部字段、来源链接、图片与批注/对比入口。
 *
 * <p>对应 docs/界面优化任务.md 第 7 节：由 MainFrame 的“鱼类详情”标签页迁移而来，
 * 内部直接承载一个 {@link FishDetailPanel} 以复用既有展示与联动逻辑，避免重复实现。</p>
 *
 * <p>图片遵循 GET_DETAIL 响应中服务器受控的 imagePath。打开弹窗时先展示基础字段，
 * 再由后台线程异步请求 GET_DETAIL；回调统一 invokeLater，且回写前校验弹窗仍可见、
 * 当前展示 id 与返回 id 一致，防止过期结果覆盖或关闭后更新已销毁组件。</p>
 */
public class FishDetailDialog extends JDialog {

    private final FishDetailPanel detailPanel;
    private final Supplier<SocketClient> socketClientSupplier;
    private final Supplier<String> sessionIdSupplier;
    private String detailId;

    public FishDetailDialog(Frame owner, Supplier<SocketClient> socketClientSupplier,
                            Supplier<String> sessionIdSupplier,
                            Consumer<Fish> onOpenAnnotation,
                            Consumer<Fish> onAddToCompare) {
        super(owner, "鱼类详情", ModalityType.APPLICATION_MODAL);
        this.socketClientSupplier = socketClientSupplier;
        this.sessionIdSupplier = sessionIdSupplier;
        this.detailPanel = new FishDetailPanel();
        // 触发联动时先关闭弹窗，再交由主界面跳转到批注/对比面板
        this.detailPanel.setOnOpenAnnotation(fish -> {
            dispose();
            if (onOpenAnnotation != null) {
                onOpenAnnotation.accept(fish);
            }
        });
        this.detailPanel.setOnAddToCompare(fish -> {
            dispose();
            if (onAddToCompare != null) {
                onAddToCompare.accept(fish);
            }
        });
        setContentPane(detailPanel);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(800, 570);
        setMinimumSize(new Dimension(680, 480));
        setLocationRelativeTo(owner);

        // Esc 关闭弹窗
        KeyStroke esc = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
        getRootPane().registerKeyboardAction(
                event -> dispose(), esc, JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    /** 打开指定鱼类的详情弹窗；异步补充 GET_DETAIL 图片与受控信息。 */
    public static void showDialog(Frame owner, Fish fish,
                                  Supplier<SocketClient> socketClientSupplier,
                                  Supplier<String> sessionIdSupplier,
                                  Consumer<Fish> onOpenAnnotation,
                                  Consumer<Fish> onAddToCompare) {
        FishDetailDialog dialog = new FishDetailDialog(
                owner, socketClientSupplier, sessionIdSupplier, onOpenAnnotation, onAddToCompare);
        if (fish != null) {
            dialog.showFish(fish);
        }
        dialog.setVisible(true);
    }

    /** 展示基础字段并异步请求详情；可在弹窗打开期间调用以切换鱼类。 */
    public void showFish(Fish fish) {
        this.detailId = fish == null ? null : fish.getId();
        detailPanel.setFish(fish);
        loadDetailAsync(fish);
    }

    /** 后台获取 GET_DETAIL，回调前校验弹窗可见且 id 一致，防止过期结果覆盖。 */
    private void loadDetailAsync(Fish fish) {
        SocketClient client = socketClientSupplier == null ? null : socketClientSupplier.get();
        if (fish == null || fish.getId() == null || client == null || !client.isConnected()) {
            return;
        }
        String id = fish.getId().trim();
        if (id.isEmpty()) {
            return;
        }
        Thread worker = new Thread(() -> {
            FishDetail detail = null;
            try {
                detail = new ClientFishService(client, sessionIdSupplier).getDetail(id);
            } catch (ClientFishService.QueryException | RuntimeException ignored) {
                // 详情获取失败时保留基础字段展示，不影响其它字段
            }
            FishDetail finalDetail = detail;
            SwingUtilities.invokeLater(() -> {
                if (!isVisible() || !id.equals(detailId)) {
                    return; // 弹窗已关闭或用户已切换鱼类，丢弃过期结果
                }
                if (finalDetail != null) {
                    detailPanel.setDetail(finalDetail);
                }
            });
        }, "fish-detail-dialog-thread");
        worker.setDaemon(true);
        worker.start();
    }

    /** 供外部读取当前详情面板（便于测试与联调）。 */
    public FishDetailPanel getDetailPanel() {
        return detailPanel;
    }
}
