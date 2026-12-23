package org.timetracker.time;

import org.springframework.stereotype.Repository;
import org.timetracker.db.Db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class TimeEntryDao {

    private static final String SELECT =
            "SELECT e.id, e.user_id, e.project_id, e.task_id, e.work_date, e.start_time, e.end_time, e.duration_sec, "
                    + "e.description, e.billable, e.source, e.import_batch_id, c.name AS client_name, p.name AS project_name, "
                    + "t.name AS task_name "
                    + "FROM time_entry e "
                    + "JOIN project p ON p.id = e.project_id "
                    + "JOIN client c ON c.id = p.client_id "
                    + "LEFT JOIN task t ON t.id = e.task_id ";

    private final Db db;

    public TimeEntryDao(Db db) {
        this.db = db;
    }

    public Optional<TimeEntry> findById(long id) {
        return db.queryOne(SELECT + "WHERE e.id = ?", TimeEntryDao::map, id);
    }

    public Optional<TimeEntry> findRunning(long userId) {
        return db.queryOne(SELECT + "WHERE e.user_id = ? AND e.duration_sec IS NULL", TimeEntryDao::map, userId);
    }

    /** Entries in [from, to] inclusive, newest first. */
    public List<TimeEntry> findForUser(long userId, LocalDate from, LocalDate to) {
        return db.query(SELECT + "WHERE e.user_id = ? AND e.work_date BETWEEN ? AND ? "
                        + "ORDER BY e.work_date DESC, COALESCE(e.start_time, e.created_at) DESC, e.id DESC",
                TimeEntryDao::map, userId, from, to);
    }

    public List<TimeEntry> findByBatch(long batchId) {
        return db.query(SELECT + "WHERE e.import_batch_id = ? ORDER BY e.work_date, e.id", TimeEntryDao::map, batchId);
    }

    public Map<LocalDate, Long> dailyTotals(long userId, LocalDate from, LocalDate to) {
        Map<LocalDate, Long> totals = new LinkedHashMap<>();
        db.query("SELECT work_date, SUM(duration_sec) AS total FROM time_entry "
                        + "WHERE user_id = ? AND work_date BETWEEN ? AND ? AND duration_sec IS NOT NULL "
                        + "GROUP BY work_date ORDER BY work_date",
                rs -> totals.put(LocalDate.parse(rs.getString("work_date")), rs.getLong("total")), userId, from, to);
        return totals;
    }

    public long insert(long userId, long projectId, Long taskId, LocalDate workDate, LocalDateTime start, LocalDateTime end,
                       Long durationSec, String description, boolean billable, EntrySource source, Long importBatchId,
                       LocalDateTime now) {
        return db.insert("INSERT INTO time_entry (user_id, project_id, task_id, work_date, start_time, end_time, duration_sec, "
                        + "description, billable, source, import_batch_id, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, projectId, taskId, workDate, start, end, durationSec, description, billable, source, importBatchId,
                now, now);
    }

    public void update(long id, long projectId, Long taskId, LocalDate workDate, LocalDateTime start, LocalDateTime end,
                       Long durationSec, String description, boolean billable, LocalDateTime now) {
        db.update("UPDATE time_entry SET project_id = ?, task_id = ?, work_date = ?, start_time = ?, end_time = ?, "
                        + "duration_sec = ?, description = ?, billable = ?, updated_at = ? WHERE id = ?",
                projectId, taskId, workDate, start, end, durationSec, description, billable, now, id);
    }

    public void stop(long id, LocalDateTime end, long durationSec, LocalDateTime now) {
        db.update("UPDATE time_entry SET end_time = ?, duration_sec = ?, updated_at = ? WHERE id = ? AND duration_sec IS NULL",
                end, durationSec, now, id);
    }

    public void delete(long id) {
        db.update("DELETE FROM time_entry WHERE id = ?", id);
    }

    /** Finished entries with times that overlap [start, end). */
    public List<TimeEntry> findOverlapping(long userId, LocalDateTime start, LocalDateTime end, Long excludeId) {
        return db.query(SELECT + "WHERE e.user_id = ? AND e.start_time IS NOT NULL AND e.end_time IS NOT NULL "
                        + "AND e.start_time < ? AND e.end_time > ? AND e.id <> ?",
                TimeEntryDao::map, userId, end, start, excludeId == null ? -1L : excludeId);
    }

    static TimeEntry map(ResultSet rs) throws SQLException {
        return new TimeEntry(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getLong("project_id"),
                Db.getLongOrNull(rs, "task_id"),
                Db.getDate(rs, "work_date"),
                Db.getDateTime(rs, "start_time"),
                Db.getDateTime(rs, "end_time"),
                Db.getLongOrNull(rs, "duration_sec"),
                rs.getString("description"),
                Db.getBool(rs, "billable"),
                EntrySource.valueOf(rs.getString("source")),
                Db.getLongOrNull(rs, "import_batch_id"),
                rs.getString("client_name"),
                rs.getString("project_name"),
                rs.getString("task_name"));
    }
}
