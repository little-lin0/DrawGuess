package com.gorkimage.drawguess.network;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NetworkManager {

    private boolean isServer;
    private int port;
    private Socket socket;
    private ServerSocket serverSocket;
    private PrintWriter writer;
    private BufferedReader reader;
    private ExecutorService executorService;
    private ConnectionListener connectionListener;
    private MessageListener messageListener;
    private boolean isRunning;

    public interface ConnectionListener {
        void onConnected();
        void onDisconnected();
        void onError(String error);
    }

    public interface MessageListener {
        void onMessageReceived(String message);
    }

    public NetworkManager(boolean isServer, int port) {
        this.isServer = isServer;
        this.port = port;
        this.executorService = Executors.newCachedThreadPool();
    }

    public void setConnectionListener(ConnectionListener listener) {
        this.connectionListener = listener;
    }

    public void setMessageListener(MessageListener listener) {
        this.messageListener = listener;
    }

    public void startServer() {
        executorService.execute(() -> {
            try {
                serverSocket = new ServerSocket(port);
                if (connectionListener != null) {
                    // 可以通知服务器已启动
                }

                // 等待客户端连接
                socket = serverSocket.accept();
                setupStreams();

                if (connectionListener != null) {
                    connectionListener.onConnected();
                }

                startListening();

            } catch (IOException e) {
                if (connectionListener != null) {
                    connectionListener.onError("服务器启动失败: " + e.getMessage());
                }
            }
        });
    }

    public void connectToServer(String ipAddress) {
        executorService.execute(() -> {
            try {
                socket = new Socket(ipAddress, port);
                setupStreams();

                if (connectionListener != null) {
                    connectionListener.onConnected();
                }

                startListening();

            } catch (IOException e) {
                if (connectionListener != null) {
                    connectionListener.onError("连接失败: " + e.getMessage());
                }
            }
        });
    }

    private void setupStreams() throws IOException {
        writer = new PrintWriter(socket.getOutputStream(), true);
        reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
    }

    private void startListening() {
        isRunning = true;
        executorService.execute(() -> {
            try {
                String message;
                while (isRunning && (message = reader.readLine()) != null) {
                    if (messageListener != null) {
                        final String finalMessage = message;
                        messageListener.onMessageReceived(finalMessage);
                    }
                }
            } catch (IOException e) {
                if (isRunning && connectionListener != null) {
                    connectionListener.onDisconnected();
                }
            }
        });
    }

    private void sendMessage(String message) {
        if (writer != null) {
            executorService.execute(() -> writer.println(message));
        }
    }

    public void sendDrawData(String drawData) {
        sendMessage("DRAW:" + drawData);
    }

    public void sendClearCanvas() {
        sendMessage("CLEAR:");
    }

    public void sendStartRound(String word) {
        sendMessage("START:" + word);
    }

    public void sendGuess(String guess) {
        sendMessage("GUESS:" + guess);
    }

    public void sendResult(boolean correct) {
        sendMessage(correct ? "CORRECT:" : "WRONG:");
    }

    public void close() {
        isRunning = false;

        try {
            if (writer != null) writer.close();
            if (reader != null) reader.close();
            if (socket != null && !socket.isClosed()) socket.close();
            if (serverSocket != null && !serverSocket.isClosed()) serverSocket.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        if (executorService != null) {
            executorService.shutdownNow();
        }
    }
}
