package com.fish.client.network;

import com.fish.client.model.ChatMessage;
import com.google.gson.JsonObject;

/**
 * 服务器主动推送消息的监听器。
 *
 * <p>由 {@link SocketClient} 的单一接收线程在收到广播/事件消息时回调；
 * 实现类若需更新 Swing 界面，应使用 SwingUtilities.invokeLater 切回 EDT。</p>
 */
public interface ServerMessageListener {

    /** 收到服务器广播的聊天消息。 */
    default void onChatMessage(ChatMessage message) {
    }

    /** 收到其他服务器事件（如批注更新、在线人数变化）。 */
    default void onServerEvent(String eventType, JsonObject data) {
    }

    /** 与服务器的连接断开（被动断开时触发，主动 close 不触发）。 */
    default void onConnectionLost(String reason) {
    }
}
