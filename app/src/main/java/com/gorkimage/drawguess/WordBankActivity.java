package com.gorkimage.drawguess;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class WordBankActivity extends AppCompatActivity {
    private static final String TAG = "WordBankActivity";
    private static final String PREFS_NAME = "DrawGuessPrefs";
    private static final String KEY_WORD_BANK = "word_bank";
    private static final int REQUEST_FILE_PICK = 1001;

    private TextView tvWordCount;
    private TextView tvWordList;
    private EditText etImportWords;
    private Button btnResetWords;
    private Button btnClearWords;
    private Button btnImportText;
    private Button btnImportFile;
    private Button btnExportWords;
    private ImageButton btnBack;

    private List<String> wordBank;
    private SharedPreferences prefs;
    private Gson gson;

    // 默认词库
    private static final List<String> DEFAULT_WORDS = Arrays.asList(
            "苹果", "香蕉", "橙子", "西瓜", "葡萄",
            "猫", "狗", "兔子", "老虎", "熊猫",
            "太阳", "月亮", "星星", "彩虹", "云朵",
            "汽车", "飞机", "火车", "轮船", "自行车",
            "书本", "铅笔", "橡皮", "尺子", "剪刀",
            "房子", "树", "花", "草", "山",
            "笑脸", "哭脸", "爱心", "星形", "圆形"
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_word_bank);

        initViews();
        initData();
        setupListeners();
        loadWordBank();
    }

    private void initViews() {
        tvWordCount = findViewById(R.id.tvWordCount);
        tvWordList = findViewById(R.id.tvWordList);
        etImportWords = findViewById(R.id.etImportWords);
        btnResetWords = findViewById(R.id.btnResetWords);
        btnClearWords = findViewById(R.id.btnClearWords);
        btnImportText = findViewById(R.id.btnImportText);
        btnImportFile = findViewById(R.id.btnImportFile);
        btnExportWords = findViewById(R.id.btnExportWords);
        btnBack = findViewById(R.id.btnBack);
    }

    private void initData() {
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        gson = new Gson();
        wordBank = new ArrayList<>();
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> finish());

        btnResetWords.setOnClickListener(v -> resetToDefault());

        btnClearWords.setOnClickListener(v -> clearWordBank());

        btnImportText.setOnClickListener(v -> importFromText());

        btnImportFile.setOnClickListener(v -> pickFile());

        btnExportWords.setOnClickListener(v -> exportWordBank());
    }

    private void loadWordBank() {
        String json = prefs.getString(KEY_WORD_BANK, null);
        if (json != null) {
            wordBank = gson.fromJson(json, new TypeToken<List<String>>(){}.getType());
        }

        if (wordBank == null || wordBank.isEmpty()) {
            wordBank = new ArrayList<>(DEFAULT_WORDS);
            saveWordBank();
        }

        updateUI();
    }

    private void saveWordBank() {
        String json = gson.toJson(wordBank);
        prefs.edit().putString(KEY_WORD_BANK, json).apply();
        updateUI();
    }

    private void updateUI() {
        // 更新数量
        tvWordCount.setText(wordBank.size() + " 个");

        // 更新列表显示
        if (wordBank.isEmpty()) {
            tvWordList.setText("词库为空，请添加词语");
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < wordBank.size(); i++) {
                sb.append(i + 1).append(". ").append(wordBank.get(i));
                if (i < wordBank.size() - 1) {
                    sb.append("\n");
                }
            }
            tvWordList.setText(sb.toString());
        }
    }

    private void resetToDefault() {
        new AlertDialog.Builder(this)
                .setTitle("确认恢复")
                .setMessage("确定要恢复到默认词库吗？当前词库将被覆盖。")
                .setPositiveButton("确定", (dialog, which) -> {
                    wordBank.clear();
                    wordBank.addAll(DEFAULT_WORDS);
                    saveWordBank();
                    Toast.makeText(this, "已恢复默认词库", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void clearWordBank() {
        new AlertDialog.Builder(this)
                .setTitle("确认清空")
                .setMessage("确定要清空词库吗？此操作不可恢复。")
                .setPositiveButton("确定", (dialog, which) -> {
                    wordBank.clear();
                    saveWordBank();
                    Toast.makeText(this, "词库已清空", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void importFromText() {
        String text = etImportWords.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "请输入要导入的词语", Toast.LENGTH_SHORT).show();
            return;
        }

        // 按逗号或换行分割
        String[] words = text.split("[,，\\n\\r]+");
        int addedCount = 0;

        for (String word : words) {
            word = word.trim();
            if (!word.isEmpty() && !wordBank.contains(word)) {
                wordBank.add(word);
                addedCount++;
            }
        }

        if (addedCount > 0) {
            saveWordBank();
            etImportWords.setText("");
            Toast.makeText(this, "成功导入 " + addedCount + " 个词语", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "没有新词语被导入", Toast.LENGTH_SHORT).show();
        }
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("text/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(intent, "选择词库文件"), REQUEST_FILE_PICK);
        } catch (android.content.ActivityNotFoundException ex) {
            Toast.makeText(this, "请安装文件管理器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_FILE_PICK && resultCode == RESULT_OK) {
            if (data != null) {
                Uri uri = data.getData();
                importFromFile(uri);
            }
        }
    }

    private void importFromFile(Uri uri) {
        try {
            InputStream inputStream = getContentResolver().openInputStream(uri);
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();

            String text = sb.toString();
            String[] words = text.split("[,，\\n\\r]+");
            int addedCount = 0;

            for (String word : words) {
                word = word.trim();
                if (!word.isEmpty() && !wordBank.contains(word)) {
                    wordBank.add(word);
                    addedCount++;
                }
            }

            if (addedCount > 0) {
                saveWordBank();
                Toast.makeText(this, "成功从文件导入 " + addedCount + " 个词语", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "没有新词语被导入", Toast.LENGTH_SHORT).show();
            }

        } catch (Exception e) {
            Toast.makeText(this, "读取文件失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void exportWordBank() {
        if (wordBank.isEmpty()) {
            Toast.makeText(this, "词库为空，无法导出", Toast.LENGTH_SHORT).show();
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (String word : wordBank) {
            sb.append(word).append("\n");
        }

        // 显示导出内容对话框
        new AlertDialog.Builder(this)
                .setTitle("导出词库")
                .setMessage("词库内容：\n\n" + sb.toString())
                .setPositiveButton("复制", (dialog, which) -> {
                    android.content.ClipboardManager clipboard =
                        (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    android.content.ClipData clip = android.content.ClipData.newPlainText("词库", sb.toString());
                    clipboard.setPrimaryClip(clip);
                    Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .show();
    }
}
