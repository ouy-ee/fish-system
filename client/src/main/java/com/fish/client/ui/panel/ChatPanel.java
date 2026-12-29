package com.fish.client.ui.panel;

import com.fish.client.model.ChatMessage;
import com.fish.client.network.ServerMessageListener;
import com.fish.client.network.SocketClient;
import com.fish.client.service.ClientChatService;
import com.fish.client.ui.util.UIStyle;
import com.fish.client.util.DialogUtil;
import com.google.gson.JsonObject;

import javax.swing.*;
import java.awt.*;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 聊天面板：消息显示区、输入框、发送按钮、当前昵称与在线状态提示。
 *
 * <p>发送请求放后台线程，接收服务器广播由 {@link ServerMessageListener} 回调，
 * 所有界面更新统一使用 SwingUtilities.invokeLater 回到 EDT；空消息不发送，
 * 连接断开显示中文提示。</p>
 */
public class ChatPanel extends JPanel {

    private static final int MAX_DISPLAY_LINES = 300;
    private static final int MAX_MESSAGE_LENGTH = 500;

    private final Supplier<SocketClient> socketClientSupplier;
    private final Supplier<String> nicknameSupplier;
    private Supplier<String> sessionIdSupplier = () -> "";

    private final JTextArea messageArea = new JTextArea();
    private final JTextField inputField = new JTextField();
    private final JButton sendButton = UIStyle.primaryButton("发送");
    private final JLabel nicknameLabel = new JLabel("当前昵称：-");
    private final JLabel onlineStatusLabel = new JLabel("未连接");

    private final Set<String> displayedKeys = new LinkedHashSet<>();
    private boolean connected;
    private boolean sending;

    public ChatPanel(Supplier<SocketClient> socketClientSupplier, Supplier<String> nicknameSupplier) {
        this.socketClientSupplier = socketClientSupplier;
        this.nicknameSupplier = nicknameSupplier;
        setLayout(new BorderLayout());
        setBackground(UIStyle.PAGE_BG);
        setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        JPanel card = UIStyle.card(new BorderLayout(0, 12), 16, 18, 16, 18);
        card.add(createHeaderPanel(), BorderLayout.NORTH);
        card.add(createMessagePanel(), BorderLayout.CENTER);
        card.add(createInputPanel(), BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);

        sendButton.addActionListener(event -> sendMessage());
        inputField.addActionListener(event -> sendMessage());
    }

    private JPanel createHeaderPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        titleRow.setOpaque(false);
        JLabel title = new JLabel("团队聊天");
        title.setFont(UIStyle.boldFont(UIStyle.FONT_SIZE_SECTION));
        title.setForeground(UIStyle.TEXT);
        titleRow.add(title);
        nicknameLabel.setFont(UIStyle.font(12, Font.PLAIN));
        nicknameLabel.setForeground(UIStyle.TEXT_SECONDARY);
        titleRow.add(nicknameLabel);
        panel.add(titleRow, BorderLayout.WEST);
        onlineStatusLabel.setFont(UIStyle.font(12, Font.BOLD));
        panel.add(onlineStatusLabel, BorderLayout.EAST);
        return panel;
    }

    private JComponent createMessagePanel() {
        messageArea.setEditable(false);
        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        UIStyle.styleTextArea(messageArea);
        messageArea.setBackground(UIStyle.TABLE_STRIPE_BG);
        JScrollPane scroll = new JScrollPane(messageArea);
        UIStyle.styleScrollPane(scroll);
        return scroll;
    }

    private JPanel createInputPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 0));
        panel.setOpaque(false);
        UIStyle.styleText(inputField);
        panel.add(inputField, BorderLayout.CENTER);
        panel.add(sendButton, BorderLayout.EAST);
        return panel;
    }

    /** 设置当前登录会话编号提供者，供发送 CHAT 请求时携带 sessionId。 */
    public void setSessionIdSupplier(Supplier<String> sessionIdSupplier) {
        this.sessionIdSupplier = sessionIdSupplier == null ? () -> "" : sessionIdSupplier;
    }

    /** 连接状态变化：更新在线提示；昵称在连接成功时由主界面同步。 */
    public void setConnected(boolean connected, String nickname) {
        this.connected = connected;
        SwingUtilities.invokeLater(() -> {
            nicknameLabel.setText("当前昵称：" + (nickname == null || nickname.isBlank() ? "-" : nickname));
            onlineStatusLabel.setText(connected ? "在线" : "未连接");
            onlineStatusLabel.setForeground(connected ? UIStyle.SUCCESS : UIStyle.DANGER);
        });
    }

    /** 聊天消息监听器，可直接注册到 SocketClient。 */
    public ServerMessageListener createMessageListener() {
        return new ServerMessageListener() {
            @Override
            public void onChatMessage(ChatMessage message) {
                appendMessage(message);
            }

            @Override
            public void onServerEvent(String eventType, JsonObject data) {
                if ("ONLINE_COUNT".equals(eventType) && data != null && data.has("count")) {
                    SwingUtilities.invokeLater(() ->
                            onlineStatusLabel.setText("在线（" + data.get("count").getAsString() + " 人）"));
                }
            }

            @Override
            public void onConnectionLost(String reason) {
                setConnected(false, nicknameSupplier == null ? null : nicknameSupplier.get());
                SwingUtilities.invokeLater(() ->
                        appendSystemNotice(reason == null || reason.isBlank()
                                ? "与服务器的连接已断开" : reason));
            }
        };
    }

    private void sendMessage() {
        String text = inputField.getText().trim();
        if (text.isEmpty()) {
            DialogUtil.showValidationError(this, "聊天消息不能为空");
            return;
        }
        if (text.length() > MAX_MESSAGE_LENGTH) {
            DialogUtil.showValidationError(this, "聊天消息不能超过 " + MAX_MESSAGE_LENGTH + " 个字符");
            return;
        }
        SocketClient client = socketClientSupplier.get();
        if (client == null || !client.isConnected()) {
            DialogUtil.showConnectFirst(this);
            return;
        }
        if (sending) {
            return;
        }
        String nickname = nicknameSupplier == null ? "" : nicknameSupplier.get();
        String sessionId = sessionIdSupplier.get();
        String messageId = ClientChatService.newMessageId();
        sending = true;
        sendButton.setEnabled(false);
        inputField.setEnabled(false);

        Thread worker = new Thread(() -> {
            String error = null;
            try {
                new ClientChatService(client).send(sessionId, messageId, text);
            } catch (ClientChatService.ChatException e) {
                error = e.getMessage();
            } catch (RuntimeException e) {
                error = "发送失败，请稍后重试";
            }
            String finalError = error;
            SwingUtilities.invokeLater(() -> {
                sending = false;
                sendButton.setEnabled(true);
                inputField.setEnabled(true);
                if (finalError != null) {
                    DialogUtil.showCooperationFailed(ChatPanel.this, finalError);
                    return;
                }
                inputField.setText("");
                // 本地立即回显；服务器广播 CHAT_MESSAGE 带相同 messageId，由 appendMessage 去重
                appendMessage(ClientChatService.localMessage(
                        messageId, nickname, text, ClientChatService.now()));
            });
        }, "fish-chat-send-thread");
        worker.setDaemon(true);
        worker.start();
    }

    /** 追加一条聊天消息（可在任意线程调用），按 messageId 去重并由 EDT 更新界面。 */
    public void appendMessage(ChatMessage message) {
        if (message == null || message.message() == null || message.message().isBlank()) {
            return;
        }
        // 优先用 messageId 去重（本地回显与服务器广播一致）；无 messageId 时回退到内容键
        String key = message.messageId().isEmpty()
                ? message.nickname() + "|" + message.message() + "|" + message.sendTime()
                : "ID:" + message.messageId();
        SwingUtilities.invokeLater(() -> {
            if (!displayedKeys.add(key)) {
                return;
            }
            String prefix = message.sendTime().isEmpty() ? "" : "[" + message.sendTime() + "] ";
            String author = message.nickname().isEmpty() ? "匿名" : message.nickname();
            messageArea.append(prefix + author + "：" + message.message() + "\n");
            trimHistory();
            messageArea.setCaretPosition(messageArea.getDocument().getLength());
        });
    }

    /** 追加系统提示（如连接断开），由 EDT 更新界面。 */
    public void appendSystemNotice(String notice) {
        SwingUtilities.invokeLater(() -> {
            messageArea.append("【系统】" + notice + "\n");
            trimHistory();
            messageArea.setCaretPosition(messageArea.getDocument().getLength());
        });
    }

    private void trimHistory() {
        if (displayedKeys.size() > MAX_DISPLAY_LINES) {
            String first = displayedKeys.iterator().next();
            displayedKeys.remove(first);
        }
    }

    public JTextArea getMessageArea() {
        return messageArea;
    }

    public JTextField getInputField() {
        return inputField;
    }

    public JButton getSendButton() {
        return sendButton;
    }

    public JLabel getNicknameLabel() {
        return nicknameLabel;
    }

    public JLabel getOnlineStatusLabel() {
        return onlineStatusLabel;
    }

    public boolean isConnected() {
        return connected;
    }
}
