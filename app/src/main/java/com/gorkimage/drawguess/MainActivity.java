package com.gorkimage.drawguess;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private RadioGroup roleGroup;
    private EditText etPlayerName;
    private EditText etIpAddress;
    private EditText etPort;
    private Button btnStart;
    private Button btnWordBank;

    private static final int DEFAULT_PORT = 8080;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        setupListeners();
    }

    private void initViews() {
        roleGroup = findViewById(R.id.roleGroup);
        etPlayerName = findViewById(R.id.etPlayerName);
        etIpAddress = findViewById(R.id.etIpAddress);
        etPort = findViewById(R.id.etPort);
        btnStart = findViewById(R.id.btnStart);
        btnWordBank = findViewById(R.id.btnWordBank);

        // 设置默认端口
        etPort.setText(String.valueOf(DEFAULT_PORT));

        // 设置默认昵称
        etPlayerName.setText("玩家" + (System.currentTimeMillis() % 1000));
    }

    private void setupListeners() {
        roleGroup.setOnCheckedChangeListener((group, checkedId) -> {
            // 如果选择服务器角色，隐藏IP输入框
            if (checkedId == R.id.rbServer) {
                etIpAddress.setEnabled(false);
                etIpAddress.setText("");
            } else {
                etIpAddress.setEnabled(true);
            }
        });

        btnStart.setOnClickListener(v -> startGame());

        btnWordBank.setOnClickListener(v -> openWordBank());
    }

    private void openWordBank() {
        Intent intent = new Intent(this, WordBankActivity.class);
        startActivity(intent);
    }

    private void startGame() {
        int selectedRoleId = roleGroup.getCheckedRadioButtonId();

        if (selectedRoleId == -1) {
            Toast.makeText(this, "请选择角色", Toast.LENGTH_SHORT).show();
            return;
        }

        String playerName = etPlayerName.getText().toString().trim();
        if (playerName.isEmpty()) {
            Toast.makeText(this, "请输入昵称", Toast.LENGTH_SHORT).show();
            return;
        }

        String portStr = etPort.getText().toString().trim();
        if (portStr.isEmpty()) {
            Toast.makeText(this, "请输入端口号", Toast.LENGTH_SHORT).show();
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portStr);
        } catch (NumberFormatException e) {
            Toast.makeText(this, "端口号格式错误", Toast.LENGTH_SHORT).show();
            return;
        }

        boolean isServer = selectedRoleId == R.id.rbServer;
        String ipAddress = null;

        if (!isServer) {
            ipAddress = etIpAddress.getText().toString().trim();
            if (ipAddress.isEmpty()) {
                Toast.makeText(this, "请输入服务器IP地址", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        // 启动WebView游戏Activity
        Intent intent = new Intent(this, WebGameActivity.class);
        intent.putExtra("IS_SERVER", isServer);
        intent.putExtra("PORT", port);
        intent.putExtra("PLAYER_NAME", playerName);
        if (ipAddress != null) {
            intent.putExtra("SERVER_URL", "ws://" + ipAddress + ":" + port);
        }
        startActivity(intent);
    }
}



