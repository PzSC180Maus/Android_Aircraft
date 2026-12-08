package com.example.aircraft_android;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import edu.hitsz.rank.SqliteScoreRecordDao;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import edu.hitsz.application.GameView;
import edu.hitsz.rank.GameDifficulty;

public class GameActivity extends AppCompatActivity {

    public static final String EXTRA_DIFFICULTY = "extra_difficulty";
    public static final String EXTRA_SOUND = "extra_sound";

    // 界面操作必须在主线程执行；游戏线程结束时通过此 Handler 投递弹窗任务。
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private GameView gameView;
    private GameDifficulty difficulty;
    private boolean dialogShowing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        Intent intent = getIntent();
        difficulty = parseDifficulty(intent.getStringExtra(EXTRA_DIFFICULTY));
        boolean sound = intent.getBooleanExtra(EXTRA_SOUND, true);

        // GameView 的结束回调来自绘图线程，post 后才在主线程显示对话框。
        gameView = new GameView(this, difficulty, sound, () -> mainHandler.post(this::showGameOverDialog));
        setContentView(gameView);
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

    // 防止页面已销毁或对话框已显示时重复弹出；三个按钮都先保存当前成绩。
    private void showGameOverDialog() {
        if (isFinishing() || isDestroyed() || dialogShowing || gameView == null || !gameView.isGameOver()) {
            return;
        }
        dialogShowing = true;
        final int finalScore = gameView.getScore();
        EditText name = new EditText(this);
        name.setSingleLine(true); name.setHint("请输入昵称（默认玩家）");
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

    // 将昵称、分数、难度和当前时间写入 SQLite；操作结束后关闭数据库帮助类。
    private void saveScore(String name, int score) {
        SqliteScoreRecordDao dao = new SqliteScoreRecordDao(this);
        try { dao.insert(name, score, difficulty, System.currentTimeMillis()); }
        finally { dao.close(); }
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
        if (gameView != null) {
            gameView.release();
            gameView = null;
        }
        super.onDestroy();
    }
}
