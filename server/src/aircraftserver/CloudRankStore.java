package aircraftserver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** File-backed cloud leaderboard; synchronized because HTTP handlers run concurrently. */
public final class CloudRankStore {
    private static final int MAX_ROWS = 100;
    private static final int TOP_ROWS = 20;

    private final Path file;
    private final List<CloudRank> ranks = new ArrayList<>();

    public CloudRankStore(Path file) {
        this.file = file;
        load();
    }

    public synchronized void add(String name, int score, String difficulty) {
        String safeName = name == null ? "" : name.trim().replace("\t", " ");
        if (safeName.isEmpty()) {
            safeName = "玩家";
        }
        if (safeName.length() > 20) {
            safeName = safeName.substring(0, 20);
        }
        String safeDifficulty = difficulty == null ? "NORMAL" : difficulty.trim().toUpperCase();
        if (!safeDifficulty.equals("EASY") && !safeDifficulty.equals("NORMAL") && !safeDifficulty.equals("HARD")) {
            safeDifficulty = "NORMAL";
        }
        ranks.add(new CloudRank(safeName, Math.max(0, score), safeDifficulty, System.currentTimeMillis()));
        ranks.sort(Comparator.comparingInt((CloudRank r) -> r.score).reversed()
                .thenComparingLong(r -> r.time));
        while (ranks.size() > MAX_ROWS) {
            ranks.remove(ranks.size() - 1);
        }
        save();
    }

    public synchronized String toJson() {
        StringBuilder out = new StringBuilder("[");
        int count = Math.min(TOP_ROWS, ranks.size());
        for (int i = 0; i < count; i++) {
            CloudRank r = ranks.get(i);
            if (i > 0) {
                out.append(',');
            }
            out.append("{\"name\":\"").append(Json.escape(r.name))
                    .append("\",\"score\":").append(r.score)
                    .append(",\"difficulty\":\"").append(Json.escape(r.difficulty))
                    .append("\",\"time\":").append(r.time).append('}');
        }
        return out.append(']').toString();
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t", 4);
                if (parts.length != 4) {
                    continue;
                }
                try {
                    ranks.add(new CloudRank(parts[0], Integer.parseInt(parts[1]), parts[2], Long.parseLong(parts[3])));
                } catch (NumberFormatException ignored) {
                }
            }
            ranks.sort(Comparator.comparingInt((CloudRank r) -> r.score).reversed()
                    .thenComparingLong(r -> r.time));
        } catch (IOException e) {
            System.err.println("读取云排行榜失败: " + e.getMessage());
        }
    }

    private void save() {
        List<String> lines = new ArrayList<>();
        for (CloudRank r : ranks) {
            lines.add(r.name + "\t" + r.score + "\t" + r.difficulty + "\t" + r.time);
        }
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, lines, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (IOException e) {
            System.err.println("保存云排行榜失败: " + e.getMessage());
        }
    }
}
