package com.gorkimage.drawguess;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

public class AssetsHttpServer extends NanoHTTPD {
    private static final String TAG = "AssetsHttpServer";
    private final Context context;
    private final Map<String, String> mimeTypes;

    public AssetsHttpServer(Context context, int port) {
        super(port);
        this.context = context;
        this.mimeTypes = new HashMap<>();
        initMimeTypes();
    }

    private void initMimeTypes() {
        mimeTypes.put("html", "text/html");
        mimeTypes.put("htm", "text/html");
        mimeTypes.put("js", "application/javascript");
        mimeTypes.put("json", "application/json");
        mimeTypes.put("css", "text/css");
        mimeTypes.put("png", "image/png");
        mimeTypes.put("jpg", "image/jpeg");
        mimeTypes.put("jpeg", "image/jpeg");
        mimeTypes.put("gif", "image/gif");
        mimeTypes.put("svg", "image/svg+xml");
        mimeTypes.put("txt", "text/plain");
    }

    @Override
    public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        Log.d(TAG, "请求: " + uri);

        // 移除开头的斜杠
        if (uri.startsWith("/")) {
            uri = uri.substring(1);
        }

        // 去掉查询参数,保证只处理资源路径
        int queryIndex = uri.indexOf('?');
        if (queryIndex >= 0) {
            uri = uri.substring(0, queryIndex);
        }

        // 检查是否是无效的请求(包含主机地址或端口号格式)
        // 例如: "10.3.1.100:8081" 或者其他看起来像主机地址的请求
        if (uri.matches("^\\d+\\.\\d+\\.\\d+\\.\\d+:\\d+.*") ||
            uri.matches("^[a-zA-Z0-9.-]+:\\d+.*")) {
            Log.w(TAG, "拒绝无效的URI请求(看起来像主机地址): " + uri);
            String errorHtml = "<html><body>" +
                    "<h1>400 Bad Request</h1>" +
                    "<p>无效的请求路径: " + uri + "</p>" +
                    "<p>请访问: <a href='/h5/index.html'>/h5/index.html</a></p>" +
                    "</body></html>";
            return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/html", errorHtml);
        }

        // 如果是根路径,重定向到 index.html
        if (uri.isEmpty() || uri.equals("")) {
            uri = "h5/index.html";
        }

        // 如果路径不包含 h5/,自动添加(排除带有主机或端口的请求)
        if (!uri.startsWith("h5/") && !uri.contains("/") && !uri.contains(":")) {
            uri = "h5/" + uri;
        }

        // 如果没有扩展名,尝试添加 .html
        if (!uri.contains(".")) {
            uri += ".html";
        }

        try {
            AssetManager assetManager = context.getAssets();
            InputStream inputStream = assetManager.open(uri);

            // 获取文件扩展名
            String extension = "";
            int lastDot = uri.lastIndexOf('.');
            if (lastDot > 0) {
                extension = uri.substring(lastDot + 1).toLowerCase();
            }

            // 获取 MIME 类型
            String mimeType = mimeTypes.getOrDefault(extension, "application/octet-stream");

            Log.d(TAG, "返回文件: " + uri + ", MIME: " + mimeType);
            return newFixedLengthResponse(Response.Status.OK, mimeType, inputStream, inputStream.available());

        } catch (IOException e) {
            Log.e(TAG, "文件未找到: " + uri, e);
            String notFoundHtml = "<html><body>" +
                    "<h1>404 Not Found</h1>" +
                    "<p>文件未找到: " + uri + "</p>" +
                    "<p>请尝试访问: <a href='/h5/index.html'>/h5/index.html</a></p>" +
                    "</body></html>";
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/html", notFoundHtml);
        }
    }
}

