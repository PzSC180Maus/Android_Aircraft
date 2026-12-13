package com.example.aircraft_android;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import edu.hitsz.application.GameView;
import edu.hitsz.net.BattleClient;
import edu.hitsz.rank.GameDifficulty;
import edu.hitsz.rank.SqliteScoreRecordDao;

public class GameActivity extends AppCompatActivity {

    public static final String EXTRA_DIFFICULTY = "extra_difficulty";
    public static final String EXTRA_SOUND = "extra_sound";

    public static final String MODE_MULTIPLAYER = "multiplayer";
    public static final String EXTRA_MODE = "extra_mode";
    public static final String EXTRA_HOST = "extra_host";
    public static final String EXTRA_PORT = "extra_port";
    public static final String EXTRA_NAME = "extra_name";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private GameView gameView;
    private GameDifficulty difficulty;
    private boolean soundEnabled;
    private boolean dialogShowing;

    private boolean multiplayer;
    private BattleClient battleClient;
    private TextView battleStatusView;
    private boolean battleEnded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        Intent intent = getIntent();
        difficulty = parseDifficulty(intent.getStringExtra(EXTRA_DIFFICULTY));
        soundEnabled = intent.getBooleanExtra(EXTRA_SOUND, true);
        multiplayer = MODE_MULTIPLAYER.equals(intent.getStringExtra(EXTRA_MODE));

        if (multiplayer) {
            startMultiplayer(intent);
        } else {
            createSoloGame();
        }
    }

    private void createSoloGame() {
        gameView = new GameView(this, difficulty, soundEnabled,
                () -> mainHandler.post(this::showGameOverDialog));
        setContentView(gameView);
    }

    private void startMultiplayer(Intent intent) {
        String host = intent.getStringExtra(EXTRA_HOST);
        int port = intent.getIntExtra(EXTRA_PORT, 8888);
        String name = intent.getStringExtra(EXTRA_NAME);
        if (host == null || host.trim().isEmpty()) {
            host = "10.0.2.2";
        }
        if (name == null || name.trim().isEmpty()) {
            name = "玩家";
        }
        showWaitingScreen("正在连接 " + host + ":" + port + " ...");

        final String finalHost = host;
        final String finalName = name;
        battleClient = new BattleClient(finalHost, port, finalName, new BattleClient.Listener() {
            @Override
            public void onWaiting() {
                mainHandler.post(() -> updateBattleStatus("已连接，等待对手加入..."));
            }

            @Override
            public void onStart(String opponentName) {
                mainHandler.post(() -> startBattleGame(opponentName));
            }

            @Override
            public void onOpponentScore(int score) {
                // GameView 每帧读取 BattleClient 的对手分数，这里不用更新 UI。
            }

            @Override
            public void onOpponentDead(int score) {
                // GameView 根据 BattleClient 状态显示“对手已阵亡”。
            }

            @Override
            public void onEnd(int myScore, int opponentScore, int winner, String reason) {
                mainHandler.post(() -> showBattleEndDialog(myScore, opponentScore, winner, reason));
            }

            @Override
            public void onError(String message) {
                mainHandler.post(() -> showBattleError(message));
            }
        });
        battleClient.connect();
    }

    private void startBattleGame(String opponentName) {
        if (isFinishing() || isDestroyed() || gameView != null || battleEnded) {
            return;
        }
        gameView = new GameView(this, difficulty, soundEnabled, null, battleClient);
        setContentView(gameView);
        Toast.makeText(this, "对手：" + opponentName, Toast.LENGTH_SHORT).show();
    }

    private void showWaitingScreen(String initialStatus) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(7, 20, 38));
        root.setPadding(48, 48, 48, 48);

        TextView title = new TextView(this);
        title.setText("联机对战");
        title.setTextColor(Color.WHITE);
        title.setTextSize(30);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        battleStatusView = new TextView(this);
        battleStatusView.setText(initialStatus);
        battleStatusView.setTextColor(Color.rgb(159, 195, 204));
        battleStatusView.setTextSize(15);
        battleStatusView.setGravity(Gravity.CENTER);
        battleStatusView.setPadding(0, 24, 0, 24);
        root.addView(battleStatusView);

        Button cancel = new Button(this);
        cancel.setText("取消并返回");
        cancel.setOnClickListener(v -> finish());
        root.addView(cancel);

        setContentView(root);
    }

    private void updateBattleStatus(String status) {
        if (battleStatusView != null) {
            battleStatusView.setText(status);
        }
    }

    private void showBattleEndDialog(int myScore, int opponentScore, int winner, String reason) {
        if (isFinishing() || isDestroyed() || battleEnded) {
            return;
        }
        battleEnded = true;
        int myPlayer = battleClient == null ? 1 : battleClient.getMyPlayer();
        stopBattleResources();

        String result;
        if ("opponent_left".equals(reason)) {
            result = "对手已离开，本局结束";
        } else if (winner == 0) {
            result = "平局";
        } else if (winner == myPlayer) {
            result = "你赢了";
        } else {
            result = "你输了";
        }

        new AlertDialog.Builder(this)
                .setTitle("对战结束")
                .setMessage("你的得分：" + myScore + "\n对手得分：" + opponentScore + "\n结果：" + result)
                .setCancelable(false)
                .setPositiveButton("返回主菜单", (dialog, which) -> returnToMainMenu())
                .show();
    }

    private void returnToMainMenu() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void showBattleError(String message) {
        if (isFinishing() || isDestroyed() || battleEnded) {
            return;
        }
        battleEnded = true;
        stopBattleResources();
        new AlertDialog.Builder(this)
                .setTitle("联机失败")
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton("返回", (dialog, which) -> returnToMainMenu())
                .show();
    }

    private void stopBattleResources() {
        if (gameView != null) {
            gameView.release();
            gameView = null;
        }
        if (battleClient != null) {
            battleClient.close();
            battleClient = null;
        }
    }

    private GameDifficulty parseDifficulty(String value) {
        if (value == null) {
            return GameDifficulty.EASY;
        }
        try {
            return GameDifficulty.valueOf(value);
        } catch (IllegalArgumentException e) {
            return GameDifficulty.EASY;
        }
    }

    // 单机结束：保存成绩并可查看排行榜；联机模式不会走这里。
    private void showGameOverDialog() {
        if (multiplayer || isFinishing() || isDestroyed() || dialogShowing
                || gameView == null || !gameView.isGameOver()) {
            return;
        }
        dialogShowing = true;
        final int finalScore = gameView.getScore();
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("请输入昵称（默认玩家）");
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(20)});
        new AlertDialog.Builder(this)
                .setTitle(R.string.game_over_title)
                .setMessage(getString(R.string.game_over_message, difficultyLabel(), finalScore))
                .setView(name)
                .setCancelable(false)
                .setPositiveButton("保存并查看排行榜", (dialog, which) -> {
                    saveScore(name.getText().toString(), finalScore);
                    dialogShowing = false;
                    startActivity(new Intent(this, LeaderboardActivity.class));
                    finish();
                })
                .setNeutralButton("保存并再来一局", (dialog, which) -> {
                    saveScore(name.getText().toString(), finalScore);
                    dialogShowing = false;
                    gameView.restart();
                })
                .setNegativeButton("保存并返回", (dialog, which) -> {
                    saveScore(name.getText().toString(), finalScore);
                    dialogShowing = false;
                    finish();
                })
                .show();
    }

    private void saveScore(String name, int score) {
        SqliteScoreRecordDao dao = new SqliteScoreRecordDao(this);
        try {
            dao.insert(name, score, difficulty, System.currentTimeMillis());
        } finally {
            dao.close();
        }
    }

    private String difficultyLabel() {
        switch (difficulty) {
            case NORMAL:
                return getString(R.string.difficulty_normal);
            case HARD:
                return getString(R.string.difficulty_hard);
            case EASY:
            default:
                return getString(R.string.difficulty_easy);
        }
    }

    @Override
    protected void onDestroy() {
        stopBattleResources();
        super.onDestroy();
    }
}
