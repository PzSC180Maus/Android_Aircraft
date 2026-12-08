package edu.hitsz.rank;

/** 一条排行榜记录；id 对应数据库主键，createdAt 是保存时的毫秒时间戳。 */
public final class ScoreRecord {
    public final long id;
    public final String name;
    public final int score;
    public final String difficulty;
    public final long createdAt;
    public ScoreRecord(long id, String name, int score, String difficulty, long createdAt) {
        this.id = id; this.name = name; this.score = score; this.difficulty = difficulty; this.createdAt = createdAt;
    }
}
