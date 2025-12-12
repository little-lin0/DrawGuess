package com.gorkimage.drawguess;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.gorkimage.drawguess.network.NetworkManager;
import com.gorkimage.drawguess.view.DrawingView;

public class GameRoomActivity extends AppCompatActivity {

    private TextView tvStatus;
    private TextView tvRole;
    private TextView tvWord;
    private DrawingView drawingView;
    private LinearLayout colorPanel;
    private LinearLayout toolPanel;
    private Button btnClear;
    private Button btnStartRound;
    private EditText etGuess;
    private Button btnGuess;

    private NetworkManager networkManager;
    private Handler mainHandler;
    private boolean isServer;
    private boolean isDrawer;
    private String currentWord;

    private static final String[] WORDS = {
        "苹果", "汽车", "房子", "太阳", "月亮",
        "星星", "树木", "花朵", "猫咪", "狗狗",
        "飞机", "船只", "自行车", "电脑", "手机",
        "书本", "铅笔", "杯子", "眼镜", "帽子"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game_room);

        mainHandler = new Handler(Looper.getMainLooper());

        initViews();
        setupNetwork();
        setupListeners();
    }

    private void initViews() {
        tvStatus = findViewById(R.id.tvStatus);
        tvRole = findViewById(R.id.tvRole);
        tvWord = findViewById(R.id.tvWord);
        drawingView = findViewById(R.id.drawingView);
        colorPanel = findViewById(R.id.colorPanel);
        toolPanel = findViewById(R.id.toolPanel);
        btnClear = findViewById(R.id.btnClear);
        btnStartRound = findViewById(R.id.btnStartRound);
        etGuess = findViewById(R.id.etGuess);
        btnGuess = findViewById(R.id.btnGuess);

        setupColorPanel();
        setupToolPanel();
    }

    private void setupColorPanel() {
        int[] colors = {
            Color.BLACK, Color.RED, Color.GREEN, Color.BLUE,
            Color.YELLOW, Color.MAGENTA, Color.CYAN, Color.WHITE
        };

        for (int color : colors) {
            Button colorBtn = new Button(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(80, 80);
            params.setMargins(8, 8, 8, 8);
            colorBtn.setLayoutParams(params);
            colorBtn.setBackgroundColor(color);
            colorBtn.setOnClickListener(v -> drawingView.setColor(color));
            colorPanel.addView(colorBtn);
        }
    }

    private void setupToolPanel() {
        String[] sizes = {"细", "中", "粗"};
        float[] strokeWidths = {5f, 10f, 20f};

        for (int i = 0; i < sizes.length; i++) {
            Button sizeBtn = new Button(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(8, 8, 8, 8);
            sizeBtn.setLayoutParams(params);
            sizeBtn.setText(sizes[i]);
            final float width = strokeWidths[i];
            sizeBtn.setOnClickListener(v -> drawingView.setStrokeWidth(width));
            toolPanel.addView(sizeBtn);
        }
    }

    private void setupNetwork() {
        isServer = getIntent().getBooleanExtra("IS_SERVER", false);
        int port = getIntent().getIntExtra("PORT", 8888);

        networkManager = new NetworkManager(isServer, port);

        networkManager.setConnectionListener(new NetworkManager.ConnectionListener() {
            @Override
            public void onConnected() {
                mainHandler.post(() -> {
                    tvStatus.setText("已连接");
                    tvStatus.setTextColor(Color.GREEN);
                    Toast.makeText(GameRoomActivity.this, "连接成功", Toast.LENGTH_SHORT).show();

                    if (isServer) {
                        btnStartRound.setVisibility(View.VISIBLE);
                    }
                });
            }

            @Override
            public void onDisconnected() {
                mainHandler.post(() -> {
                    tvStatus.setText("连接断开");
                    tvStatus.setTextColor(Color.RED);
                    Toast.makeText(GameRoomActivity.this, "连接断开", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String error) {
                mainHandler.post(() -> {
                    Toast.makeText(GameRoomActivity.this, "错误: " + error, Toast.LENGTH_SHORT).show();
                });
            }
        });

        networkManager.setMessageListener(message -> {
            mainHandler.post(() -> handleMessage(message));
        });

        drawingView.setDrawListener(drawData -> {
            if (isDrawer && networkManager != null) {
                networkManager.sendDrawData(drawData);
            }
        });

        // 启动网络连接
        if (isServer) {
            tvStatus.setText("等待连接...");
            String ipAddress = getIntent().getStringExtra("IP_ADDRESS");
            networkManager.startServer();
        } else {
            tvStatus.setText("连接中...");
            String ipAddress = getIntent().getStringExtra("IP_ADDRESS");
            networkManager.connectToServer(ipAddress);
        }
    }

    private void setupListeners() {
        btnClear.setOnClickListener(v -> {
            if (isDrawer) {
                drawingView.clear();
                networkManager.sendClearCanvas();
            }
        });

        btnStartRound.setOnClickListener(v -> startNewRound());

        btnGuess.setOnClickListener(v -> {
            String guess = etGuess.getText().toString().trim();
            if (!guess.isEmpty() && !isDrawer) {
                networkManager.sendGuess(guess);
                etGuess.setText("");
            }
        });
    }

    private void startNewRound() {
        // 随机选择一个词语
        currentWord = WORDS[(int) (Math.random() * WORDS.length)];

        // 服务器是画家，客户端是猜词者
        isDrawer = true;
        updateRoleUI();

        // 清空画布
        drawingView.clear();
        drawingView.setEnabled(true);

        // 发送开始游戏消息
        networkManager.sendStartRound(currentWord);

        tvWord.setText("当前词语: " + currentWord);
        tvWord.setVisibility(View.VISIBLE);
        btnStartRound.setVisibility(View.GONE);
    }

    private void handleMessage(String message) {
        String[] parts = message.split(":", 2);
        if (parts.length < 2) return;

        String type = parts[0];
        String data = parts[1];

        switch (type) {
            case "DRAW":
                if (!isDrawer) {
                    drawingView.drawFromData(data);
                }
                break;

            case "CLEAR":
                if (!isDrawer) {
                    drawingView.clear();
                }
                break;

            case "START":
                isDrawer = false;
                currentWord = data;
                updateRoleUI();
                drawingView.clear();
                drawingView.setEnabled(false);
                tvWord.setText("请猜词语 (长度: " + data.length() + " 个字)");
                tvWord.setVisibility(View.VISIBLE);
                break;

            case "GUESS":
                if (isDrawer) {
                    checkGuess(data);
                }
                break;

            case "CORRECT":
                showResult(true);
                break;

            case "WRONG":
                Toast.makeText(this, "猜错了，再试试！", Toast.LENGTH_SHORT).show();
                break;
        }
    }

    private void checkGuess(String guess) {
        if (guess.equals(currentWord)) {
            networkManager.sendResult(true);
            showResult(true);
        } else {
            networkManager.sendResult(false);
        }
    }

    private void showResult(boolean correct) {
        String message = correct ? "恭喜！猜对了！\n词语是: " + currentWord : "游戏结束";

        new AlertDialog.Builder(this)
            .setTitle("游戏结果")
            .setMessage(message)
            .setPositiveButton("再来一局", (dialog, which) -> {
                if (isServer) {
                    startNewRound();
                } else {
                    btnStartRound.setVisibility(View.GONE);
                    tvWord.setVisibility(View.GONE);
                    drawingView.clear();
                }
            })
            .setNegativeButton("退出", (dialog, which) -> finish())
            .setCancelable(false)
            .show();
    }

    private void updateRoleUI() {
        if (isDrawer) {
            tvRole.setText("你的角色: 画家");
            drawingView.setEnabled(true);
            colorPanel.setVisibility(View.VISIBLE);
            toolPanel.setVisibility(View.VISIBLE);
            btnClear.setVisibility(View.VISIBLE);
            etGuess.setVisibility(View.GONE);
            btnGuess.setVisibility(View.GONE);
        } else {
            tvRole.setText("你的角色: 猜词者");
            drawingView.setEnabled(false);
            colorPanel.setVisibility(View.GONE);
            toolPanel.setVisibility(View.GONE);
            btnClear.setVisibility(View.GONE);
            etGuess.setVisibility(View.VISIBLE);
            btnGuess.setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (networkManager != null) {
            networkManager.close();
        }
    }
}
