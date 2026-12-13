package com.example.aircraft_android;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

import edu.hitsz.rank.ScoreRecord;
import edu.hitsz.rank.SqliteScoreRecordDao;

/**
 * 云排行榜：上传本机 SQLite 中的最高分，并从 HTTP 服务端拉取全服前 20。
 * 网络请求全部在子线程，结果通过 runOnUiThread 回主线程。
 */
public class CloudLeaderboardActivity extends AppCompatActivity {

    private EditText hostInput;
    private EditText portInput;
    private EditText nameInput;
    private TextView statusView;
    private TextView listView;
    private ScoreRecord bestRecord;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        setContentView(R.layout.activity_cloud);

        hostInput = findViewById(R.id.cloud_host);
        portInput = findViewById(R.id.cloud_port);
        nameInput = findViewById(R.id.cloud_name);
        statusView = findViewById(R.id.cloud_status);
        listView = findViewById(R.id.cloud_list);

        loadLocalBest();
        findViewById(R.id.btn_cloud_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_upload).setOnClickListener(v -> uploadBest());
        findViewById(R.id.btn_refresh).setOnClickListener(v -> refresh());
    }

    private void loadLocalBest() {
        SqliteScoreRecordDao dao = new SqliteScoreRecordDao(this);
        try {
            List<ScoreRecord> records = dao.loadAll();
            if (!records.isEmpty()) {
                bestRecord = records.get(0);
                nameInput.setText(bestRecord.name);
                statusView.setText("本机最高分：" + bestRecord.score + "（" + bestRecord.difficulty + "）");
            } else {
                statusView.setText("本机暂无成绩，先玩一局再上传");
            }
        } finally {
            dao.close();
        }
    }

    private void uploadBest() {
        if (bestRecord == null) {
            statusView.setText("本机暂无成绩，请先完成一局游戏");
            return;
        }
        final String base;
        try {
            base = baseUrl();
        } catch (IllegalArgumentException e) {
            statusView.setText(e.getMessage());
            return;
        }
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            name = "玩家";
        }
        final String body;
        try {
            JSONObject json = new JSONObject();
            json.put("name", name);
            json.put("score", bestRecord.score);
            json.put("difficulty", bestRecord.difficulty);
            body = json.toString();
        } catch (Exception e) {
            statusView.setText("构造请求失败：" + e.getMessage());
            return;
        }

        statusView.setText("正在上传本机最高分...");
        new Thread(() -> {
            try {
                http("POST", base + "/api/ranks", body);
                runOnUiThread(() -> {
                    statusView.setText("上传成功，正在刷新榜单...");
                    refresh();
                });
            } catch (Exception e) {
                runOnUiThread(() -> statusView.setText("上传失败：" + e.getMessage()));
            }
        }, "cloud-upload").start();
    }

    private void refresh() {
        final String base;
        try {
            base = baseUrl();
        } catch (IllegalArgumentException e) {
            statusView.setText(e.getMessage());
            return;
        }
        statusView.setText("正在加载云端榜单...");
        new Thread(() -> {
            try {
                String json = http("GET", base + "/api/ranks", null);
                JSONArray array = new JSONArray(json);
                StringBuilder text = new StringBuilder();
                for (int i = 0; i < array.length(); i++) {
                    JSONObject row = array.getJSONObject(i);
                    text.append(i + 1).append(".  ")
                            .append(row.optString("name", "玩家")).append("    ")
                            .append(row.optInt("score", 0)).append(" 分    ")
                            .append(row.optString("difficulty", "")).append('\n');
                }
                if (text.length() == 0) {
                    text.append("云端暂无成绩");
                }
                final String result = text.toString();
                runOnUiThread(() -> {
                    listView.setText(result);
                    statusView.setText("已刷新，共 " + array.length() + " 条");
                });
            } catch (Exception e) {
                runOnUiThread(() -> statusView.setText("刷新失败：" + e.getMessage()));
            }
        }, "cloud-refresh").start();
    }

    private String baseUrl() {
        String host = hostInput.getText().toString().trim();
        if (host.startsWith("http://")) {
            host = host.substring(7);
        }
        if (host.startsWith("https://")) {
            host = host.substring(8);
        }
        if (host.isEmpty()) {
            throw new IllegalArgumentException("请填写服务器地址");
        }
        int port;
        try {
            port = Integer.parseInt(portInput.getText().toString().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("端口格式不正确");
        }
        return "http://" + host + ":" + port;
    }

    private String http(String method, String url, String body) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setRequestMethod(method);
        connection.setRequestProperty("Accept", "application/json");
        try {
            if ("POST".equals(method)) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readAll(stream);
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " " + response);
            }
            return response;
        } finally {
            connection.disconnect();
        }
    }

    private String readAll(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }
}
