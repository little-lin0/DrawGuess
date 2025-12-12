package com.gorkimage.drawguess;

import android.util.Log;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.util.HashSet;
import java.util.Set;

public class GameWebSocketServer extends WebSocketServer {
    private static final String TAG = "GameWebSocketServer";
    private Set<WebSocket> clients = new HashSet<>();
    private ServerStartCallback startCallback;
    private boolean isRunning = false;

    public interface ServerStartCallback {
        void onServerStarted();
        void onServerError(Exception e);
    }

    public GameWebSocketServer(int port) {
        super(new InetSocketAddress(port));
        Log.d(TAG, "WebSocket服务器初始化,端口: " + port);
        // 设置连接丢失超时为0,禁用自动ping/pong
        setConnectionLostTimeout(0);
        // 设置地址重用,避免"Address already in use"错误
        setReuseAddr(true);
    }

    public void setStartCallback(ServerStartCallback callback) {
        this.startCallback = callback;
    }

    public boolean isServerRunning() {
        return isRunning;
    }

    @Override
    public void onOpen(WebSocket conn, ClientHandshake handshake) {
        clients.add(conn);
        Log.d(TAG, "新客户端连接: " + conn.getRemoteSocketAddress());
        Log.d(TAG, "当前连接数: " + clients.size());
    }

    @Override
    public void onClose(WebSocket conn, int code, String reason, boolean remote) {
        clients.remove(conn);
        Log.d(TAG, "客户端断开: " + conn.getRemoteSocketAddress());

        // 通知其他客户端
        String message = "{\"type\":\"PEER_DISCONNECTED\",\"data\":{\"name\":\"玩家\"}}";
        broadcast(message);
    }

    @Override
    public void onMessage(WebSocket conn, String message) {
        Log.d(TAG, "收到消息: " + message);

        // 转发消息给所有其他客户端
        broadcast(message, conn);
    }

    @Override
    public void onError(WebSocket conn, Exception ex) {
        Log.e(TAG, "WebSocket错误", ex);
        if (conn != null) {
            clients.remove(conn);
        }

        // 如果服务器还未启动就出错,通知回调
        if (!isRunning && startCallback != null) {
            startCallback.onServerError(ex);
        }
    }

    @Override
    public void onStart() {
        isRunning = true;
        Log.d(TAG, "WebSocket服务器启动成功,监听端口: " + getPort());
        if (startCallback != null) {
            startCallback.onServerStarted();
        }
    }

    /**
     * 广播消息给所有客户端
     */
    public void broadcast(String message) {
        for (WebSocket client : clients) {
            if (client.isOpen()) {
                client.send(message);
            }
        }
    }

    /**
     * 广播消息给除了发送者之外的所有客户端
     */
    public void broadcast(String message, WebSocket sender) {
        for (WebSocket client : clients) {
            if (client != sender && client.isOpen()) {
                client.send(message);
            }
        }
    }

    /**
     * 获取连接的客户端数量
     */
    public int getClientCount() {
        return clients.size();
    }

    /**
     * 停止服务器
     */
    public void stopServer() {
        try {
            isRunning = false;
            stop();
            Log.d(TAG, "WebSocket服务器已停止");
        } catch (Exception e) {
            Log.e(TAG, "停止服务器失败", e);
        }
    }
}

