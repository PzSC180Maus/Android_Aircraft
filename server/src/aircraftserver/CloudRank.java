package aircraftserver;

/** One row of the cloud leaderboard. */
public final class CloudRank {
    public final String name;
    public final int score;
    public final String difficulty;
    public final long time;

    public CloudRank(String name, int score, String difficulty, long time) {
        this.name = name;
        this.score = score;
        this.difficulty = difficulty;
        this.time = time;
    }
}
