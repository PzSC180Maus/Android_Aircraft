package aircraftserver;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Pairs two clients and owns the active rooms. */
public final class BattleServer {
    private final int port;
    private final List<ClientHandler> waiting = new ArrayList<>();
    private final Set<BattleRoom> rooms = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public BattleServer(int port) {
        this.port = port;
    }

    public void start() throws IOException {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("[BATTLE] 对战服务已启动: 0.0.0.0:" + port);
            while (true) {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(this, socket);
                Thread thread = new Thread(handler, "battle-client-" + socket.getPort());
                thread.setDaemon(true);
                thread.start();
            }
        }
    }

    public synchronized void enqueue(ClientHandler client) {
        if (client.isClosed()) {
            return;
        }
        if (!waiting.contains(client)) {
            waiting.add(client);
        }
        if (waiting.size() == 1) {
            client.send("{\"type\":\"WAITING\"}");
            System.out.println("[BATTLE] 等待玩家: " + client.getName());
            return;
        }
        ClientHandler p1 = waiting.remove(0);
        ClientHandler p2 = waiting.remove(0);
        BattleRoom room = new BattleRoom(this, p1, p2);
        rooms.add(room);
        room.start();
    }

    public synchronized void onWaitingDisconnect(ClientHandler client) {
        waiting.remove(client);
    }

    public void removeRoom(BattleRoom room) {
        rooms.remove(room);
    }
}
