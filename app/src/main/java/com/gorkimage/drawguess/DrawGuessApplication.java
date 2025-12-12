package com.gorkimage.drawguess;

import android.app.Application;
import android.util.Log;

public class DrawGuessApplication extends Application {
    private static final String TAG = "DrawGuessApplication";

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "应用启动");
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        Log.d(TAG, "应用终止,关闭所有服务器");
        // 确保关闭所有WebSocket服务器
        WebGameActivity.shutdownAllServers();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        Log.w(TAG, "内存不足警告");
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.d(TAG, "内存修剪级别: " + level);

        // 当应用进入后台且系统需要内存时,关闭服务器
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            Log.d(TAG, "应用进入后台,考虑关闭服务器以释放资源");
            // 可选:在这里关闭服务器
            // WebGameActivity.shutdownAllServers();
        }
    }
}
