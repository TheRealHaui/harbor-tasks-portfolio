package org.timetracker.analysis;

/** Columns available in detail mode (one row per time entry). */
public enum DetailColumn {
    ENTRY_ID("Entry ID", ColumnType.INTEGER, "e.id"),
    DATE("Date", ColumnType.DATE, "e.work_date"),
    USER("User", ColumnType.TEXT, "u.display_name"),
    USERNAME("Username", ColumnType.TEXT, "u.username"),
    CLIENT("Client", ColumnType.TEXT, "c.name"),
    PROJECT("Project", ColumnType.TEXT, "p.name"),
    PROJECT_CODE("Project code", ColumnType.TEXT, "p.code"),
    TASK("Task", ColumnType.TEXT, "t.name"),
    START("Start", ColumnType.TIME, "strftime('%H:%M', e.start_time)"),
    END("End", ColumnType.TIME, "strftime('%H:%M', e.end_time)"),
    HOURS("Hours", ColumnType.DECIMAL, "ROUND(e.duration_sec / 3600.0, 2)"),
    DURATION("Duration (h:mm)", ColumnType.TEXT, "printf('%d:%02d', e.duration_sec / 3600, (e.duration_sec % 3600) / 60)"),
    DESCRIPTION("Description", ColumnType.TEXT, "e.description"),
    BILLABLE("Billable", ColumnType.TEXT, "CASE e.billable WHEN 1 THEN 'yes' ELSE 'no' END"),
    SOURCE("Source", ColumnType.TEXT, "e.source");

    private final String label;
    private final ColumnType type;
    private final String sql;

    DetailColumn(String label, ColumnType type, String sql) {
        this.label = label;
        this.type = type;
        this.sql = sql;
    }

    public String label() { return label; }
    public ColumnType type() { return type; }
    String sql() { return sql; }
}
