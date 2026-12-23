package org.timetracker.time;

import org.springframework.stereotype.Repository;
import org.timetracker.db.Db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class ImportBatchDao {

    private final Db db;

    public ImportBatchDao(Db db) {
        this.db = db;
    }

    public long insert(long userId, String fileName, LocalDateTime now) {
        return db.insert("INSERT INTO import_batch (user_id, file_name, entry_count, imported_at) VALUES (?, ?, 0, ?)",
                userId, fileName, now);
    }

    public void updateCount(long id, int count) {
        db.update("UPDATE import_batch SET entry_count = ? WHERE id = ?", count, id);
    }

    public Optional<ImportBatch> findById(long id) {
        return db.queryOne("SELECT * FROM import_batch WHERE id = ?", ImportBatchDao::map, id);
    }

    public List<ImportBatch> findForUser(long userId) {
        return db.query("SELECT * FROM import_batch WHERE user_id = ? ORDER BY imported_at DESC, id DESC LIMIT 50",
                ImportBatchDao::map, userId);
    }

    /** Entries go with it (ON DELETE CASCADE). */
    public void delete(long id) {
        db.update("DELETE FROM import_batch WHERE id = ?", id);
    }

    static ImportBatch map(ResultSet rs) throws SQLException {
        return new ImportBatch(rs.getLong("id"), rs.getLong("user_id"), rs.getString("file_name"), rs.getInt("entry_count"),
                Db.getDateTime(rs, "imported_at"));
    }
}
