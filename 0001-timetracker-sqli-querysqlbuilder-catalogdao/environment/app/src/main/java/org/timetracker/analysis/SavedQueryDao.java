package org.timetracker.analysis;

import org.springframework.stereotype.Repository;
import org.timetracker.db.Db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class SavedQueryDao {

    private static final String SELECT =
            "SELECT q.id, q.owner_id, u.display_name AS owner_name, q.name, q.description, q.shared, q.definition_json, "
                    + "q.created_at, q.updated_at, q.last_run_at FROM saved_query q JOIN app_user u ON u.id = q.owner_id ";

    private final Db db;

    public SavedQueryDao(Db db) {
        this.db = db;
    }

    public Optional<SavedQuery> findById(long id) {
        return db.queryOne(SELECT + "WHERE q.id = ?", SavedQueryDao::map, id);
    }

    /** Own queries plus queries shared by others. */
    public List<SavedQuery> findVisibleTo(long userId) {
        return db.query(SELECT + "WHERE q.owner_id = ? OR q.shared = 1 ORDER BY q.name COLLATE NOCASE, q.id",
                SavedQueryDao::map, userId);
    }

    public List<SavedQuery> findAll() {
        return db.query(SELECT + "ORDER BY q.name COLLATE NOCASE, q.id", SavedQueryDao::map);
    }

    public long insert(long ownerId, String name, String description, boolean shared, String json, LocalDateTime now) {
        return db.insert("INSERT INTO saved_query (owner_id, name, description, shared, definition_json, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)", ownerId, name, description, shared, json, now, now);
    }

    public void update(long id, String name, String description, boolean shared, String json, LocalDateTime now) {
        db.update("UPDATE saved_query SET name = ?, description = ?, shared = ?, definition_json = ?, updated_at = ? WHERE id = ?",
                name, description, shared, json, now, id);
    }

    public void markRun(long id, LocalDateTime now) {
        db.update("UPDATE saved_query SET last_run_at = ? WHERE id = ?", now, id);
    }

    public void delete(long id) {
        db.update("DELETE FROM saved_query WHERE id = ?", id);
    }

    static SavedQuery map(ResultSet rs) throws SQLException {
        return new SavedQuery(rs.getLong("id"), rs.getLong("owner_id"), rs.getString("owner_name"), rs.getString("name"),
                rs.getString("description"), Db.getBool(rs, "shared"), rs.getString("definition_json"),
                Db.getDateTime(rs, "created_at"), Db.getDateTime(rs, "updated_at"), Db.getDateTime(rs, "last_run_at"));
    }
}
