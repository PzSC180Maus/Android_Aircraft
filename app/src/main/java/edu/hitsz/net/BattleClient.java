package edu.hitsz.net;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * TCP long connection to the standalone battle server.
 *
 * One line = one JSON message. All listener callbacks happen on the network
 * thread; the Activity is responsible for posting UI work to the main thread.
 */
public final class BattleClient {

    public interface Listener {
        void onWaiting();

        void onStart(String opponentName);

        void onOpponentScore(int score);

        void onOpponentDead(int score);

        void onEnd(int myScore, int opponentScore, int winner, String reason);

        void onError(String message);
    }

    private final String host;
    private final int port;
    private final String name;
    private final Listener listener;

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private Thread thread;

    private volatile boolean closed;
    private volatile boolean started;
    private volatile boolean connected;
    private volatile int myPlayer;
    private volatile int opponentScore;
    private volatile String status = "准备连接";

    public BattleClient(String host, int port, String name, Listener listener) {
        this.host = host;
        this.port = port;
        this.name = name;
        this.listener = listener;
    }

    public void connect() {
        if (thread != null) {
            return;
        }
        thread = new Thread(this::run, "battle-client");
        thread.start();
    }

    private void run() {
        try {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, port), 5000);
            socket = s;
            connected = true;
            status = "已连接，发送加入请求";
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
            send("{\"type\":\"JOIN\",\"name\":\"" + escape(name) + "\"}");

            String line;
            while (!closed && (line = in.readLine()) != null) {
                handle(line);
            }
        } catch (Exception e) {
            if (!closed) {
                status = "连接失败";
                listener.onError("连接服务器失败：" + e.getMessage());
            }
        } finally {
            closeQuietly();
        }
    }

    private void handle(String line) {
        try {
            JSONObject obj = new JSONObject(line);
            String type = obj.optString("type");
            if ("WELCOME".equals(type)) {
                myPlayer = obj.optInt("player", 1);
                status = "等待对手加入...";
            } else if ("WAITING".equals(type)) {
                status = "已连接，等待对手加入...";
                listener.onWaiting();
            } else if ("START".equals(type)) {
                started = true;
                status = "对战开始";
                String opponent = obj.optString("opponent", "对手");
                listener.onStart(opponent);
            } else if ("SCORE".equals(type)) {
                int player = obj.optInt("player", 0);
                int score = obj.optInt("score", 0);
                if (player != myPlayer) {
                    opponentScore = score;
                    listener.onOpponentScore(score);
                }
            } else if ("OPPONENT_DEAD".equals(type)) {
                opponentScore = obj.optInt("score", opponentScore);
                status = "对手已阵亡，继续战斗";
                listener.onOpponentDead(opponentScore);
            } else if ("END".equals(type)) {
                status = "对战结束";
                int myScore = obj.optInt("myScore", 0);
                int oppScore = obj.optInt("oppScore", opponentScore);
                int winner = obj.optInt("winner", 0);
                String reason = obj.optString("reason", "both_dead");
                listener.onEnd(myScore, oppScore, winner, reason);
                closed = true;
            } else if ("ERROR".equals(type)) {
                listener.onError(obj.optString("message", "服务器返回错误"));
            }
        } catch (Exception e) {
            status = "报文解析失败";
            listener.onError("服务器报文异常：" + e.getMessage());
        }
    }

    public synchronized void sendScore(int score) {
        send("{\"type\":\"SCORE\",\"score\":" + Math.max(0, score) + "}");
    }

    public synchronized void sendDead(int score) {
        send("{\"type\":\"DEAD\",\"score\":" + Math.max(0, score) + "}");
    }

    private synchronized void send(String message) {
        if (closed || out == null) {
            return;
        }
        out.println(message);
        out.flush();
    }

    public int getOpponentScore() {
        return opponentScore;
    }

    public String getStatus() {
        return status;
    }

    public boolean isStarted() {
        return started;
    }

    public int getMyPlayer() {
        return myPlayer;
    }

    public boolean isConnected() {
        return connected && !closed;
    }

    public void close() {
        closed = true;
        closeQuietly();
        Thread t = thread;
        if (t != null) {
            t.interrupt();
        }
    }

    private void closeQuietly() {
        connected = false;
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (Exception ignored) {
        }
        socket = null;
        in = null;
        out = null;
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
