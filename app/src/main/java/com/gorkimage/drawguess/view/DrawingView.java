package com.gorkimage.drawguess.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class DrawingView extends View {

    private Paint paint;
    private Path path;
    private List<PathData> paths;
    private Bitmap bitmap;
    private Canvas bitmapCanvas;
    private int currentColor = Color.BLACK;
    private float currentStrokeWidth = 10f;
    private DrawListener drawListener;

    public interface DrawListener {
        void onDraw(String drawData);
    }

    public DrawingView(Context context) {
        super(context);
        init();
    }

    public DrawingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DrawingView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        paint = new Paint();
        paint.setAntiAlias(true);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(currentColor);
        paint.setStrokeWidth(currentStrokeWidth);

        path = new Path();
        paths = new ArrayList<>();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (bitmap != null) {
            bitmap.recycle();
        }
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmapCanvas = new Canvas(bitmap);
        bitmapCanvas.drawColor(Color.WHITE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, 0, 0, null);
        }

        // 绘制当前路径
        for (PathData pathData : paths) {
            paint.setColor(pathData.color);
            paint.setStrokeWidth(pathData.strokeWidth);
            canvas.drawPath(pathData.path, paint);
        }

        paint.setColor(currentColor);
        paint.setStrokeWidth(currentStrokeWidth);
        canvas.drawPath(path, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }

        float x = event.getX();
        float y = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                path.moveTo(x, y);
                sendDrawData("DOWN", x, y);
                return true;

            case MotionEvent.ACTION_MOVE:
                path.lineTo(x, y);
                sendDrawData("MOVE", x, y);
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
                path.lineTo(x, y);
                bitmapCanvas.drawPath(path, paint);
                paths.add(new PathData(new Path(path), currentColor, currentStrokeWidth));
                path.reset();
                sendDrawData("UP", x, y);
                invalidate();
                return true;
        }

        return false;
    }

    private void sendDrawData(String action, float x, float y) {
        if (drawListener != null) {
            String data = action + "," + x + "," + y + "," + currentColor + "," + currentStrokeWidth;
            drawListener.onDraw(data);
        }
    }

    public void drawFromData(String data) {
        String[] parts = data.split(",");
        if (parts.length < 5) return;

        String action = parts[0];
        float x = Float.parseFloat(parts[1]);
        float y = Float.parseFloat(parts[2]);
        int color = Integer.parseInt(parts[3]);
        float strokeWidth = Float.parseFloat(parts[4]);

        Paint remotePaint = new Paint();
        remotePaint.setAntiAlias(true);
        remotePaint.setStyle(Paint.Style.STROKE);
        remotePaint.setStrokeJoin(Paint.Join.ROUND);
        remotePaint.setStrokeCap(Paint.Cap.ROUND);
        remotePaint.setColor(color);
        remotePaint.setStrokeWidth(strokeWidth);

        switch (action) {
            case "DOWN":
                path.moveTo(x, y);
                break;

            case "MOVE":
                path.lineTo(x, y);
                invalidate();
                break;

            case "UP":
                path.lineTo(x, y);
                bitmapCanvas.drawPath(path, remotePaint);
                paths.add(new PathData(new Path(path), color, strokeWidth));
                path.reset();
                invalidate();
                break;
        }
    }

    public void clear() {
        path.reset();
        paths.clear();
        if (bitmapCanvas != null) {
            bitmapCanvas.drawColor(Color.WHITE);
        }
        invalidate();
    }

    public void setColor(int color) {
        this.currentColor = color;
        paint.setColor(color);
    }

    public void setStrokeWidth(float width) {
        this.currentStrokeWidth = width;
        paint.setStrokeWidth(width);
    }

    public void setDrawListener(DrawListener listener) {
        this.drawListener = listener;
    }

    private static class PathData {
        Path path;
        int color;
        float strokeWidth;

        PathData(Path path, int color, float strokeWidth) {
            this.path = path;
            this.color = color;
            this.strokeWidth = strokeWidth;
        }
    }
}
