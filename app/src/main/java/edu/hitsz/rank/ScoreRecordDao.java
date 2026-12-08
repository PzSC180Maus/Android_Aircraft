package edu.hitsz.rank;
import java.util.List;
/** 成绩存取接口：页面通过这些操作读取、插入和删除记录。 */
public interface ScoreRecordDao {
    long insert(String name, int score, GameDifficulty difficulty, long timestamp);
    List<ScoreRecord> loadAll();
    boolean delete(long id);
}
