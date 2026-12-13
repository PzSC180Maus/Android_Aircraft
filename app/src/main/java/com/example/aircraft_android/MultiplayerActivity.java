package com.example.aircraft_android;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import edu.hitsz.rank.GameDifficulty;

/** 联机大厅：只负责收集服务器地址、端口和昵称，然后交给 GameActivity 建连。 */
public class MultiplayerActivity extends AppCompatActivity {

    private static final String PREFS = "aircraft_settings";
    private static final String KEY_SOUND = "sound_enabled";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        setContentView(R.layout.activity_multiplayer);

        EditText host = findViewById(R.id.edit_host);
        EditText port = findViewById(R.id.edit_port);
        EditText name = findViewById(R.id.edit_name);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_connect).setOnClickListener(v -> {
            String hostText = host.getText().toString().trim();
            String portText = port.getText().toString().trim();
            String nameText = name.getText().toString().trim();
            if (hostText.isEmpty()) {
                Toast.makeText(this, "请填写服务器地址", Toast.LENGTH_SHORT).show();
                return;
            }
            int portValue;
            try {
                portValue = Integer.parseInt(portText);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "端口格式不正确", Toast.LENGTH_SHORT).show();
                return;
            }
            if (portValue < 1 || portValue > 65535) {
                Toast.makeText(this, "端口范围应为 1~65535", Toast.LENGTH_SHORT).show();
                return;
            }
            if (nameText.isEmpty()) {
                nameText = "玩家";
            }
            SharedPreferences preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
            boolean sound = preferences.getBoolean(KEY_SOUND, true);

            Intent intent = new Intent(this, GameActivity.class);
            intent.putExtra(GameActivity.EXTRA_MODE, GameActivity.MODE_MULTIPLAYER);
            intent.putExtra(GameActivity.EXTRA_DIFFICULTY, GameDifficulty.NORMAL.name());
            intent.putExtra(GameActivity.EXTRA_HOST, hostText);
            intent.putExtra(GameActivity.EXTRA_PORT, portValue);
            intent.putExtra(GameActivity.EXTRA_NAME, nameText);
            intent.putExtra(GameActivity.EXTRA_SOUND, sound);
            startActivity(intent);
        });
    }
}
