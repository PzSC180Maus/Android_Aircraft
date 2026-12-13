package aircraftserver;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** One Android client connection. */
public final class ClientHandler implements Runnable {
    private final BattleServer server;
    private final Socket socket;
    private BufferedReader in;
    private PrintWriter out;

    private String name = "玩家";
    private int playerId;
    private BattleRoom room;
    private boolean joined;
    private boolean closed;

    public ClientHandler(BattleServer server, Socket socket) {
        this.server = server;
        this.socket = socket;
    }

    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            String line;
            while ((line = in.readLine()) != null) {
                handle(line);
            }
        } catch (IOException e) {
            // Normal disconnect or network reset; the room handles notification.
        } finally {
            close();
        }
    }

    private void handle(String line) {
        String type = Json.string(line, "type");
        if ("JOIN".equals(type)) {
            if (joined) {
                return;
            }
            joined = true;
            String requested = Json.string(line, "name");
            if (requested != null && !requested.trim().isEmpty()) {
                name = requested.trim();
                if (name.length() > 20) {
                    name = name.substring(0, 20);
                }
            }
            server.enqueue(this);
        } else if ("SCORE".equals(type)) {
            int score = Json.integer(line, "score", 0);
            BattleRoom r = room;
            if (r != null) {
                r.onScore(this, score);
            }
        } else if ("DEAD".equals(type)) {
            int score = Json.integer(line, "score", 0);
            BattleRoom r = room;
            if (r != null) {
                r.onDead(this, score);
            }
        } else if ("LEAVE".equals(type)) {
            close();
        }
    }

    public synchronized boolean send(String message) {
        if (closed || out == null) {
            return false;
        }
        try {
            out.println(message);
            out.flush();
            return true;
        } catch (RuntimeException e) {
            close();
            return false;
        }
    }

    public String getName() {
        return name;
    }

    public int getPlayerId() {
        return playerId;
    }

    public void setPlayerId(int playerId) {
        this.playerId = playerId;
    }

    public BattleRoom getRoom() {
        return room;
    }

    public void setRoom(BattleRoom room) {
        this.room = room;
    }

    public boolean isClosed() {
        return closed;
    }

    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
        server.onWaitingDisconnect(this);
        BattleRoom r = room;
        room = null;
        if (r != null) {
            r.onDisconnect(this);
        }
    }
}
