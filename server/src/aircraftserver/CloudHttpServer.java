package aircraftserver;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

/** Cloud leaderboard over HTTP: POST /api/ranks uploads, GET /api/ranks lists. */
public final class CloudHttpServer {
    private CloudHttpServer() {
    }

    public static void start(int port, CloudRankStore store) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/ranks", exchange -> handleRanks(exchange, store));
        server.createContext("/", exchange -> {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                respond(exchange, 405, "{\"error\":\"method not allowed\"}");
                return;
            }
            String text = "AircraftWar cloud server\n"
                    + "GET  /api/ranks\n"
                    + "POST /api/ranks  {\"name\":\"玩家\",\"score\":100,\"difficulty\":\"NORMAL\"}\n";
            respond(exchange, 200, text, "text/plain; charset=utf-8");
        });
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("[HTTP] 云排行榜已启动: http://0.0.0.0:" + port + "/api/ranks");
    }

    private static void handleRanks(HttpExchange exchange, CloudRankStore store) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if ("GET".equalsIgnoreCase(method)) {
                respond(exchange, 200, store.toJson());
                return;
            }
            if (!"POST".equalsIgnoreCase(method)) {
                respond(exchange, 405, "{\"error\":\"method not allowed\"}");
                return;
            }
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String name = Json.string(body, "name");
            int score = Json.integer(body, "score", 0);
            String difficulty = Json.string(body, "difficulty");
            if (score < 0) {
                respond(exchange, 400, "{\"error\":\"score must be >= 0\"}");
                return;
            }
            store.add(name, score, difficulty);
            respond(exchange, 200, "{\"code\":0}");
        } catch (RuntimeException e) {
            respond(exchange, 500, "{\"error\":\"" + Json.escape(e.getMessage()) + "\"}");
        }
    }

    private static void respond(HttpExchange exchange, int code, String body) throws IOException {
        respond(exchange, code, body, "application/json; charset=utf-8");
    }

    private static void respond(HttpExchange exchange, int code, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
