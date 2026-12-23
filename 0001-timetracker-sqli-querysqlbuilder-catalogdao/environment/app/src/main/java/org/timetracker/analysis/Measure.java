package org.timetracker.analysis;

public enum Measure {
    HOURS("Hours", ColumnType.DECIMAL, "ROUND(SUM(e.duration_sec) / 3600.0, 2)", true),
    BILLABLE_HOURS("Billable hours", ColumnType.DECIMAL,
            "ROUND(SUM(CASE WHEN e.billable = 1 THEN e.duration_sec ELSE 0 END) / 3600.0, 2)", true),
    NON_BILLABLE_HOURS("Non-billable hours", ColumnType.DECIMAL,
            "ROUND(SUM(CASE WHEN e.billable = 0 THEN e.duration_sec ELSE 0 END) / 3600.0, 2)", true),
    BILLABLE_PERCENT("Billable %", ColumnType.DECIMAL,
            "ROUND(100.0 * SUM(CASE WHEN e.billable = 1 THEN e.duration_sec ELSE 0 END) / NULLIF(SUM(e.duration_sec), 0), 1)", false),
    ENTRY_COUNT("Entries", ColumnType.INTEGER, "COUNT(*)", true),
    AVG_ENTRY_HOURS("Avg hours per entry", ColumnType.DECIMAL, "ROUND(AVG(e.duration_sec) / 3600.0, 2)", false),
    PERSON_DAYS("Person-days worked", ColumnType.INTEGER, "COUNT(DISTINCT e.user_id || '|' || e.work_date)", false),
    USER_COUNT("Distinct users", ColumnType.INTEGER, "COUNT(DISTINCT e.user_id)", false),
    FIRST_DATE("First date", ColumnType.DATE, "MIN(e.work_date)", false),
    LAST_DATE("Last date", ColumnType.DATE, "MAX(e.work_date)", false);

    private final String label;
    private final ColumnType type;
    private final String sql;
    /** Values of groups can be summed up to a total (used for pivot totals). */
    private final boolean additive;

    Measure(String label, ColumnType type, String sql, boolean additive) {
        this.label = label;
        this.type = type;
        this.sql = sql;
        this.additive = additive;
    }

    public String label() { return label; }
    public ColumnType type() { return type; }
    public boolean additive() { return additive; }
    String sql() { return sql; }
}
