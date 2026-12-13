package edu.hitsz.application;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.List;

import edu.hitsz.basic.AbstractFlyingObject;
import edu.hitsz.music.AudioManager;
import edu.hitsz.net.BattleClient;
import edu.hitsz.rank.GameDifficulty;

/**
 * Android 游戏画面：SurfaceView 提供独立画布，Runnable 在子线程中驱动更新与绘制。
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    private final SurfaceHolder holder;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    // 游戏线程和主线程的触屏回调都会访问 game，用同一把锁保护状态。
    private final Object gameLock = new Object();

    private final GameDifficulty difficulty;
    private final boolean soundEnabled;
    private final Runnable onGameOver;
    private final AudioManager audio;
    private final BattleClient battleClient;

    private volatile boolean running;
    private Thread thread;
    private Game game;
    private float scale = 1;
    private int backgroundY;
    private boolean firstSurface = true;
    private boolean gameOverNotified;
    private boolean released;
    private int lastSentScore = -1;
    private long lastScoreSentAt;
    private boolean deadSent;

    public GameView(Context context, GameDifficulty difficulty, boolean soundEnabled, Runnable onGameOver) {
        this(context, difficulty, soundEnabled, onGameOver, null);
    }

    public GameView(Context context, GameDifficulty difficulty, boolean soundEnabled,
                    Runnable onGameOver, BattleClient battleClient) {
        super(context);
        this.difficulty = difficulty == null ? GameDifficulty.EASY : difficulty;
        this.soundEnabled = soundEnabled;
        this.onGameOver = onGameOver;
        this.battleClient = battleClient;

        // 加载 Android 图片资源并按难度选背景；音频管理器仅保存应用 Context。
        ImageManager.init(context.getApplicationContext());
        ImageManager.applyDifficultyBackground(this.difficulty);
        audio = new AudioManager(context, soundEnabled);
        game = createGame();

        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
    }

    // 难度子类提供不同参数和递进规则，游戏循环仍由 Game 统一执行。
    private Game createGame() {
        switch (difficulty) {
            case NORMAL:
                return new NormalGame(null, audio);
            case HARD:
                return new HardGame(null, audio);
            case EASY:
            default:
                return new EasyGame(null, audio);
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder h) {
        // Surface 可绘制后启动线程；Surface 重建时恢复而不是重新创建音乐。
        if (firstSurface) {
            audio.playBgm();
            firstSurface = false;
        } else {
            audio.resumeBgm();
        }
        running = true;
        thread = new Thread(this, "aircraft-game");
        thread.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder h, int format, int w, int hgt) {
        synchronized (gameLock) {
            if (w <= 0 || hgt <= 0) {
                return;
            }
            // 逻辑宽度固定为 512；宽高使用同一比例，保持飞机图片不变形。
            // 用真实画面高度反推逻辑高度，使可触摸的战场覆盖整个屏幕。
            int oldHeight = Main.WINDOW_HEIGHT;
            scale = w / (float) Main.WINDOW_WIDTH;
            Main.WINDOW_HEIGHT = Math.max(1, Math.round(hgt / scale));
            game.moveHero(game.getHero().getLocationX(),
                    Math.round(game.getHero().getLocationY() * (Main.WINDOW_HEIGHT / (float) oldHeight)));
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder h) {
        // 停止循环并等待线程退出，避免继续向已经销毁的 Surface 画图。
        audio.pauseAll();
        running = false;
        if (thread != null) {
            boolean interrupted = false;
            while (thread.isAlive()) {
                try {
                    thread.join();
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
    }

    @Override
    public void run() {
        while (running) {
            long start = android.os.SystemClock.uptimeMillis();
            Canvas c = null;
            boolean notifyGameOver = false;
            try {
                // 一轮依次获取画布、推进游戏状态、绘制，再释放画布并提交。
                c = holder.lockCanvas();
                if (c != null) {
                    synchronized (gameLock) {
                        game.tick();
                        drawGame(c);
                        if (battleClient != null) {
                            int score = game.getScore();
                            long now = android.os.SystemClock.uptimeMillis();
                            if (score != lastSentScore && now - lastScoreSentAt >= 150) {
                                lastSentScore = score;
                                lastScoreSentAt = now;
                                battleClient.sendScore(score);
                            }
                            if (game.isGameOver() && !deadSent) {
                                deadSent = true;
                                battleClient.sendDead(score);
                            }
                        } else if (game.isGameOver() && !gameOverNotified) {
                            gameOverNotified = true;
                            notifyGameOver = true;
                        }
                    }
                }
            } finally {
                if (c != null) {
                    holder.unlockCanvasAndPost(c);
                }
            }
            // 回调在绘图线程触发；GameActivity 再通过 Handler 切到主线程显示弹窗。
            if (notifyGameOver && onGameOver != null) {
                onGameOver.run();
            }
            // 每轮目标间隔约 40 ms，即约 25 次/秒；单轮超过 40 ms 时不会额外等待。
            long delay = 40 - (android.os.SystemClock.uptimeMillis() - start);
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private void drawGame(Canvas c) {
        c.drawColor(Color.BLACK);
        // 按原始宽高比纵向平铺背景，并滚动偏移量以覆盖较高的屏幕。
        int tileHeight = Math.max(1, Math.round(c.getWidth()
                * (ImageManager.BACKGROUND_IMAGE.getHeight() / (float) ImageManager.BACKGROUND_IMAGE.getWidth())));
        int scroll = Math.round(backgroundY * scale) % tileHeight;
        for (int top = scroll - tileHeight; top < c.getHeight(); top += tileHeight) {
            c.drawBitmap(ImageManager.BACKGROUND_IMAGE, null,
                    new Rect(0, top, c.getWidth(), top + tileHeight), paint);
        }
        // 画布坐标从屏幕像素切换到游戏逻辑坐标；下方对象使用同一比例缩放。
        c.save();
        c.scale(scale, scale);
        backgroundY = (backgroundY + 1) % Math.max(1, Math.round(tileHeight / scale));

        drawObjects(c, game.getEnemyBullets());
        drawObjects(c, game.getHeroBullets());
        drawObjects(c, game.getEnemies());
        drawObjects(c, game.getSupplies());
        drawObject(c, game.getHero());

        paint.setColor(Color.RED);
        paint.setTextSize(22);
        paint.setFakeBoldText(true);
        c.drawText("SCORE: " + game.getScore(), 10, 25, paint);
        c.drawText("LIFE: " + game.getHp(), 10, 50, paint);
        paint.setTextSize(15);
        c.drawText("MODE: " + game.getDifficulty().name(), 10, 70, paint);

        if (battleClient != null) {
            paint.setColor(Color.WHITE);
            paint.setTextSize(14);
            c.drawText("OPP: " + battleClient.getOpponentScore(), 10, 90, paint);
            String battleStatus = game.isGameOver() ? "你已阵亡，等待结算..." : battleClient.getStatus();
            c.drawText(battleStatus, 10, 108, paint);
            paint.setColor(Color.RED);
        }

        if (game.isGameOver()) {
            if (battleClient != null) {
                paint.setTextSize(32);
                c.drawText("YOU DIED", 165, Main.WINDOW_HEIGHT / 2f, paint);
                paint.setTextSize(16);
                c.drawText("WAITING FOR RESULT", 155, Main.WINDOW_HEIGHT / 2f + 30, paint);
            } else {
                paint.setTextSize(42);
                c.drawText("GAME OVER", 125, Main.WINDOW_HEIGHT / 2f, paint);
            }
        }
        paint.setColor(Color.WHITE);
        paint.setFakeBoldText(false);
        c.restore();
    }

    private void drawObjects(Canvas c, List<? extends AbstractFlyingObject> objects) {
        for (AbstractFlyingObject o : objects) {
            drawObject(c, o);
        }
    }

    private void drawObject(Canvas c, AbstractFlyingObject o) {
        c.drawBitmap(o.getImage(), o.getLocationX() - o.getWidth() / 2f,
                o.getLocationY() - o.getHeight() / 2f, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // 按下或拖动时，将屏幕坐标除以缩放比例，反算为游戏逻辑坐标。
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                || event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            synchronized (gameLock) {
                if (!game.isGameOver()) {
                    game.moveHero((int) (event.getX() / scale), (int) (event.getY() / scale));
                }
            }
            return true;
        }
        return true;
    }

    // 重建本局状态；HeroAircraft 的单例状态在 Game 构造时会重置。
    public void restart() {
        if (battleClient != null) {
            return;
        }
        synchronized (gameLock) {
            game = createGame();
            backgroundY = 0;
            gameOverNotified = false;
            lastSentScore = -1;
            deadSent = false;
        }
        audio.playBgm();
    }

    public int getScore() {
        synchronized (gameLock) {
            return game.getScore();
        }
    }

    public boolean isGameOver() {
        synchronized (gameLock) {
            return game.isGameOver();
        }
    }

    public void release() {
        if (released) {
            return;
        }
        released = true;
        running = false;
        Thread t = thread;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
        audio.release();
    }
}
