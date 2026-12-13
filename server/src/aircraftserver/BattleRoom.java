package aircraftserver;

/** A match between exactly two clients. */
public final class BattleRoom {
    private final BattleServer server;
    private final ClientHandler p1;
    private final ClientHandler p2;
    private final int[] scores = new int[3];
    private final boolean[] dead = new boolean[3];
    private boolean ended;

    public BattleRoom(BattleServer server, ClientHandler p1, ClientHandler p2) {
        this.server = server;
        this.p1 = p1;
        this.p2 = p2;
    }

    public synchronized void start() {
        p1.setPlayerId(1);
        p2.setPlayerId(2);
        p1.setRoom(this);
        p2.setRoom(this);
        p1.send("{\"type\":\"WELCOME\",\"player\":1}");
        p2.send("{\"type\":\"WELCOME\",\"player\":2}");
        p1.send("{\"type\":\"START\",\"player\":1,\"opponent\":\"" + Json.escape(p2.getName()) + "\"}");
        p2.send("{\"type\":\"START\",\"player\":2,\"opponent\":\"" + Json.escape(p1.getName()) + "\"}");
        System.out.println("[BATTLE] 开局: " + p1.getName() + " vs " + p2.getName());
    }

    public synchronized void onScore(ClientHandler client, int score) {
        if (ended) {
            return;
        }
        int player = playerOf(client);
        if (player == 0 || dead[player]) {
            return;
        }
        scores[player] = clamp(score);
        int other = 3 - player;
        sendTo(other, "{\"type\":\"SCORE\",\"player\":" + player + ",\"score\":" + scores[player] + "}");
    }

    public synchronized void onDead(ClientHandler client, int score) {
        if (ended) {
            return;
        }
        int player = playerOf(client);
        if (player == 0 || dead[player]) {
            return;
        }
        dead[player] = true;
        scores[player] = clamp(score);
        int other = 3 - player;
        sendTo(other, "{\"type\":\"OPPONENT_DEAD\",\"score\":" + scores[player] + "}");
        System.out.println("[BATTLE] 玩家" + player + " 阵亡，得分 " + scores[player]);
        if (dead[1] && dead[2]) {
            end(winnerByScore(), "both_dead");
        }
    }

    public synchronized void onDisconnect(ClientHandler client) {
        if (ended) {
            return;
        }
        int player = playerOf(client);
        if (player == 0) {
            return;
        }
        end(3 - player, "opponent_left");
    }

    private void end(int winner, String reason) {
        if (ended) {
            return;
        }
        ended = true;
        sendEnd(p1, 1, winner, reason);
        sendEnd(p2, 2, winner, reason);
        p1.setRoom(null);
        p2.setRoom(null);
        server.removeRoom(this);
        System.out.println("[BATTLE] 结束: winner=" + winner + ", reason=" + reason
                + ", scores=" + scores[1] + ":" + scores[2]);
    }

    private void sendEnd(ClientHandler client, int player, int winner, String reason) {
        int other = 3 - player;
        client.send("{\"type\":\"END\",\"winner\":" + winner
                + ",\"reason\":\"" + reason + "\""
                + ",\"myScore\":" + scores[player]
                + ",\"oppScore\":" + scores[other] + "}");
    }

    private int winnerByScore() {
        if (scores[1] == scores[2]) {
            return 0;
        }
        return scores[1] > scores[2] ? 1 : 2;
    }

    private int playerOf(ClientHandler client) {
        if (client == p1) {
            return 1;
        }
        if (client == p2) {
            return 2;
        }
        return 0;
    }

    private void sendTo(int player, String message) {
        if (player == 1) {
            p1.send(message);
        } else if (player == 2) {
            p2.send(message);
        }
    }

    private int clamp(int score) {
        return Math.max(0, Math.min(999_999_999, score));
    }
}
