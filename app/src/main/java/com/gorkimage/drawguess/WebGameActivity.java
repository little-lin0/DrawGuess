package com.gorkimage.drawguess;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.util.Log;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

public class WebGameActivity extends AppCompatActivity {
    private static final String TAG = "WebGameActivity";
    private WebView webView;
    private android.widget.TextView tvLoadingHint;
    private GameWebSocketServer webSocketServer;
    private AssetsHttpServer httpServer;
    private boolean isServer;
    private int port;
    private int httpPort; // HTTP 服务器端口
    private static GameWebSocketServer staticWebSocketServer = null; // 静态引用,避免重复创建
    private static int activeServerInstances = 0; // 跟踪活跃的服务器实例数量

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 设置全屏模式,隐藏状态栏和导航栏
        getWindow().getDecorView().setSystemUiVisibility(
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
            | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );

        setContentView(R.layout.activity_web_game);

        // 检查是否从 Intent 启动(从 MainActivity 跳转)
        boolean hasIntent = getIntent().hasExtra("IS_SERVER");

        if (hasIntent) {
            // 从 MainActivity 跳转过来,直接加载游戏页面
            isServer = getIntent().getBooleanExtra("IS_SERVER", false);
            port = getIntent().getIntExtra("PORT", 8080);
            String playerName = getIntent().getStringExtra("PLAYER_NAME");
            if (playerName == null || playerName.isEmpty()) {
                playerName = "玩家" + System.currentTimeMillis() % 1000;
            }

            Log.d(TAG, "从 MainActivity 启动 - 角色: " + (isServer ? "服务器" : "客户端") + ", 玩家: " + playerName);

            // 如果是服务器,启动WebSocket服务器
            if (isServer) {
                startWebSocketServer();
                activeServerInstances++;
            }

            // 初始化WebView并加载游戏页面
            initWebView(playerName, false);
        } else {
            // 直接启动,加载 index.html 首页
            Log.d(TAG, "直接启动 - 加载首页");
            initWebView(null, true);
        }
    }

    private void startWebSocketServer() {
        // 检查是否已有运行中的服务器
        if (staticWebSocketServer != null && staticWebSocketServer.isServerRunning()) {
            Log.w(TAG, "WebSocket服务器已在运行,复用现有实例");
            webSocketServer = staticWebSocketServer;

            String ipAddress = getLocalIpAddress();
            runOnUiThread(() -> {
                Toast.makeText(this,
                    "使用现有服务器\nws://" + ipAddress + ":" + port,
                    Toast.LENGTH_LONG).show();
            });
            return;
        }

        try {
            // 启动 WebSocket 服务器(端口 8080)
            webSocketServer = new GameWebSocketServer(port);
            staticWebSocketServer = webSocketServer;

            // 设置启动回调
            webSocketServer.setStartCallback(new GameWebSocketServer.ServerStartCallback() {
                @Override
                public void onServerStarted() {
                    String ipAddress = getLocalIpAddress();
                    Log.d(TAG, "WebSocket服务器已就绪: ws://" + ipAddress + ":" + port);

                    runOnUiThread(() -> {
                        Toast.makeText(WebGameActivity.this,
                            "WebSocket服务器已启动\nws://" + ipAddress + ":" + port,
                            Toast.LENGTH_LONG).show();

                        // 通知WebView服务器已就绪
                        if (webView != null) {
                            webView.evaluateJavascript(
                                "javascript:if(typeof onServerReady === 'function') { onServerReady(); }",
                                null
                            );
                        }
                    });
                }

                @Override
                public void onServerError(Exception e) {
                    Log.e(TAG, "WebSocket服务器启动失败", e);
                    runOnUiThread(() -> {
                        String errorMsg = "启动服务器失败: " + e.getMessage();
                        if (e.getMessage() != null && e.getMessage().contains("Address already in use")) {
                            errorMsg = "端口 " + port + " 已被占用\n请稍后重试或重启应用";
                        }
                        Toast.makeText(WebGameActivity.this, errorMsg, Toast.LENGTH_LONG).show();
                    });
                }
            });

            webSocketServer.start();

            // 启动 HTTP 服务器(端口 8081,避免冲突)
            httpPort = port + 1;
            httpServer = new AssetsHttpServer(this, httpPort);
            httpServer.start();

            String ipAddress = getLocalIpAddress();
            Log.d(TAG, "正在启动WebSocket服务器: ws://" + ipAddress + ":" + port);
            Log.d(TAG, "HTTP服务器启动在: http://" + ipAddress + ":" + httpPort);

            runOnUiThread(() ->
                Toast.makeText(this,
                    "正在启动服务器...\n" +
                    "WebSocket: ws://" + ipAddress + ":" + port + "\n" +
                    "HTTP: http://" + ipAddress + ":" + httpPort,
                    Toast.LENGTH_SHORT).show()
            );
        } catch (Exception e) {
            Log.e(TAG, "启动服务器失败", e);
            runOnUiThread(() ->
                Toast.makeText(this, "启动服务器失败: " + e.getMessage(),
                    Toast.LENGTH_LONG).show()
            );
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void initWebView(String playerName, boolean loadIndexPage) {
        webView = findViewById(R.id.webView);
        tvLoadingHint = findViewById(R.id.tvLoadingHint);

        // 配置WebView
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        // 支持缩放
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);

        // 自适应屏幕
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);

        // 添加JavaScript接口,用于获取WebSocket服务器地址
        webView.addJavascriptInterface(new WebAppInterface(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                Log.d(TAG, "URL 跳转: " + url);

                // 如果是跳转到 game.html,检查是否需要启动服务器
                if (url.contains("game.html")) {
                    // 解析 URL 参数
                    android.net.Uri uri = android.net.Uri.parse(url);
                    String role = uri.getQueryParameter("role");

                    if ("server".equals(role) && (webSocketServer == null || !webSocketServer.isServerRunning())) {
                        // 启动 WebSocket 服务器
                        isServer = true;
                        port = 8080;
                        startWebSocketServer();
                        activeServerInstances++;

                        // 延迟加载页面,等待服务器启动
                        new android.os.Handler().postDelayed(() -> {
                            view.loadUrl(url);
                        }, 800);
                        return true;
                    }
                }

                view.loadUrl(url);
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                Log.d(TAG, "开始加载页面: " + url);
                if (tvLoadingHint != null) {
                    tvLoadingHint.setText("正在加载: " + url.substring(url.lastIndexOf('/') + 1));
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                Log.d(TAG, "页面加载完成: " + url);
                Toast.makeText(WebGameActivity.this, "页面加载完成", Toast.LENGTH_SHORT).show();

                // 如果是服务器模式且加载的是game.html,注入WebSocket地址
                if (isServer && url.contains("game.html") && webSocketServer != null) {
                    String wsAddress = "ws://localhost:" + port;
                    String jsCode = "javascript:if(typeof setWebSocketAddress === 'function') { setWebSocketAddress('" + wsAddress + "'); }";
                    view.evaluateJavascript(jsCode, null);
                    Log.d(TAG, "已注入WebSocket地址: " + wsAddress);
                }

                // 隐藏加载提示
                if (tvLoadingHint != null) {
                    tvLoadingHint.setVisibility(android.view.View.GONE);
                }
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                Log.e(TAG, "页面加载错误: " + description + ", URL: " + failingUrl);
                Toast.makeText(WebGameActivity.this, "加载失败: " + description, Toast.LENGTH_LONG).show();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                super.onProgressChanged(view, newProgress);
                Log.d(TAG, "加载进度: " + newProgress + "%");
            }

            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage consoleMessage) {
                Log.d(TAG, "JS Console: " + consoleMessage.message() +
                    " -- From line " + consoleMessage.lineNumber() +
                    " of " + consoleMessage.sourceId());
                return true;
            }
        });

        // 构建URL
        String url;
        if (loadIndexPage) {
            // 加载首页
            url = "file:///android_asset/h5/index.html";
            Log.d(TAG, "准备加载首页: " + url);
            Toast.makeText(this, "正在加载首页...", Toast.LENGTH_SHORT).show();
        } else {
            // 加载游戏页面
            String role = isServer ? "server" : "client";
            String serverUrl = isServer ? "" : getIntent().getStringExtra("SERVER_URL");

            url = "file:///android_asset/h5/game.html" +
                    "?role=" + role +
                    "&name=" + android.net.Uri.encode(playerName) +
                    "&rounds=3";

            if (!isServer && serverUrl != null && !serverUrl.isEmpty()) {
                // 确保 serverUrl 格式正确
                url += "&server=" + android.net.Uri.encode(serverUrl);
                Log.d(TAG, "客户端模式 - 服务器地址: " + serverUrl);
            }

            Log.d(TAG, "准备加载游戏页面: " + url);
            Log.d(TAG, "角色: " + role + ", 玩家名: " + playerName);
            Toast.makeText(this, "正在加载游戏界面...", Toast.LENGTH_SHORT).show();
        }

        webView.loadUrl(url);
        Log.d(TAG, "已调用 loadUrl");
    }

    private String getLocalIpAddress() {
        try {
            for (Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
                 en.hasMoreElements();) {
                NetworkInterface intf = en.nextElement();
                for (Enumeration<InetAddress> enumIpAddr = intf.getInetAddresses();
                     enumIpAddr.hasMoreElements();) {
                    InetAddress inetAddress = enumIpAddr.nextElement();
                    if (!inetAddress.isLoopbackAddress() &&
                        inetAddress.getHostAddress().indexOf(':') == -1) {
                        return inetAddress.getHostAddress();
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "获取IP地址失败", e);
        }
        return "localhost";
    }

    @Override
    protected void onPause() {
        super.onPause();
        Log.d(TAG, "Activity onPause");
    }

    @Override
    protected void onStop() {
        super.onStop();
        Log.d(TAG, "Activity onStop");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "Activity onDestroy - isServer: " + isServer + ", activeServerInstances: " + activeServerInstances);

        // 如果是服务器模式,减少活跃实例计数
        if (isServer && activeServerInstances > 0) {
            activeServerInstances--;
            Log.d(TAG, "减少服务器实例计数,剩余: " + activeServerInstances);
        }

        // 当没有活跃的服务器实例时,停止WebSocket服务器
        if (activeServerInstances <= 0 && staticWebSocketServer != null) {
            Log.d(TAG, "没有活跃的服务器实例,停止WebSocket服务器");
            staticWebSocketServer.stopServer();
            staticWebSocketServer = null;
            webSocketServer = null;
        }

        // 停止HTTP服务器
        if (httpServer != null) {
            Log.d(TAG, "停止HTTP服务器");
            httpServer.stop();
            httpServer = null;
        }

        // 清理WebView
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            // 用户按返回键退出,确保清理资源
            super.onBackPressed();
        }
    }

    @Override
    public void finish() {
        Log.d(TAG, "Activity finish() called");
        super.finish();
    }

    // 静态方法:强制关闭所有服务器(可用于应用退出时)
    public static void shutdownAllServers() {
        if (staticWebSocketServer != null) {
            Log.d(TAG, "强制关闭所有WebSocket服务器");
            staticWebSocketServer.stopServer();
            staticWebSocketServer = null;
        }
        activeServerInstances = 0;
    }

    // JavaScript接口类
    public class WebAppInterface {
        @android.webkit.JavascriptInterface
        public String getWebSocketAddress() {
            if (isServer && webSocketServer != null) {
                return "ws://localhost:" + port;
            }
            return "";
        }

        @android.webkit.JavascriptInterface
        public boolean isServerMode() {
            return isServer;
        }

        @android.webkit.JavascriptInterface
        public void openWordBankActivity() {
            // 在UI线程中启动WordBankActivity
            runOnUiThread(() -> {
                android.content.Intent intent = new android.content.Intent(
                    WebGameActivity.this,
                    WordBankActivity.class
                );
                startActivity(intent);
            });
        }

        @android.webkit.JavascriptInterface
        public void closeServer() {
            // JavaScript可以调用此方法主动关闭服务器
            runOnUiThread(() -> {
                if (isServer && webSocketServer != null) {
                    Log.d(TAG, "JavaScript请求关闭服务器");
                    activeServerInstances = 0;
                    webSocketServer.stopServer();
                    staticWebSocketServer = null;
                    webSocketServer = null;
                    Toast.makeText(WebGameActivity.this, "服务器已关闭", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }
}

