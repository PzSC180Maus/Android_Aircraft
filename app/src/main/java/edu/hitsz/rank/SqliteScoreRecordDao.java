package edu.hitsz.rank;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/**
 * 排行榜 SQLite 实现：SQLiteOpenHelper 管理数据库创建，DAO 接口约定成绩存取操作。
 * 数据库属于应用私有存储，应用卸载或清除应用数据时会被删除。
 */
public final class SqliteScoreRecordDao extends SQLiteOpenHelper implements ScoreRecordDao {
    public SqliteScoreRecordDao(Context context) { super(context.getApplicationContext(), "rank.db", null, 1); }
    // 首次创建 rank.db 时建表；_id 唯一标识记录，避免同名或同分时删错。
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE rank (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, score INTEGER NOT NULL, difficulty TEXT NOT NULL, created_at INTEGER NOT NULL)");
    }
    // 当前数据库版本为 1，尚无升级逻辑；修改表结构并升版本时需要编写迁移。
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }
    @Override public long insert(String name, int score, GameDifficulty difficulty, long timestamp) {
        // ContentValues 把列名与值绑定；空昵称统一使用“玩家”。
        ContentValues values = new ContentValues();
        String trimmed = name == null ? "" : name.trim();
        values.put("name", trimmed.isEmpty() ? "玩家" : trimmed);
        values.put("score", score); values.put("difficulty", difficulty.name()); values.put("created_at", timestamp);
        return getWritableDatabase().insertOrThrow("rank", null, values);
    }
    @Override public List<ScoreRecord> loadAll() {
        List<ScoreRecord> records = new ArrayList<>();
        // 按分数降序、时间升序、ID 升序查询；try-with-resources 自动关闭 Cursor。
        try (Cursor c = getReadableDatabase().query("rank", new String[]{"_id", "name", "score", "difficulty", "created_at"}, null, null, null, null, "score DESC, created_at ASC, _id ASC")) {
            while (c.moveToNext()) records.add(new ScoreRecord(c.getLong(0), c.getString(1), c.getInt(2), c.getString(3), c.getLong(4)));
        }
        return records;
    }
    // 通过主键和占位参数删除一条记录，返回是否确实删除了记录。
    @Override public boolean delete(long id) { return getWritableDatabase().delete("rank", "_id=?", new String[]{Long.toString(id)}) > 0; }
}
