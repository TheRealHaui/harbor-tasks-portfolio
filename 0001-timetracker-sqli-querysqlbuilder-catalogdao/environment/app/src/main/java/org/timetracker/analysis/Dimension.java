package org.timetracker.analysis;

import java.util.List;

/**
 * Things the analysis can group by. The SQL fragments here (and in Measure/DetailColumn)
 * are the only SQL that ends up in generated queries besides fixed joins - user input
 * never becomes SQL text, it is always bound as a parameter.
 * <p>
 * select: what is displayed, group: what identifies a group, sort: how groups are ordered.
 */
public enum Dimension {
    USER("User", ColumnType.TEXT, "u.display_name", "u.id", "u.display_name"),
    CLIENT("Client", ColumnType.TEXT, "c.name", "c.id", "c.name"),
    // display of PROJECT and TASK is extended by the builder depending on the other dimensions
    PROJECT("Project", ColumnType.TEXT, "p.name", "p.id", "c.name", "p.name"),
    TASK("Task", ColumnType.TEXT, "COALESCE(t.name, '(no task)')", "e.project_id, e.task_id", "c.name", "p.name", "t.name"),
    DATE("Date", ColumnType.DATE, "e.work_date", "e.work_date", "e.work_date"),
    WEEK("Week (Monday)", ColumnType.DATE, "date(e.work_date, 'weekday 0', '-6 days')",
            "date(e.work_date, 'weekday 0', '-6 days')", "date(e.work_date, 'weekday 0', '-6 days')"),
    MONTH("Month", ColumnType.TEXT, "strftime('%Y-%m', e.work_date)", "strftime('%Y-%m', e.work_date)",
            "strftime('%Y-%m', e.work_date)"),
    QUARTER("Quarter", ColumnType.TEXT,
            "strftime('%Y', e.work_date) || '-Q' || ((CAST(strftime('%m', e.work_date) AS INTEGER) + 2) / 3)",
            "strftime('%Y', e.work_date), ((CAST(strftime('%m', e.work_date) AS INTEGER) + 2) / 3)",
            "strftime('%Y', e.work_date)", "((CAST(strftime('%m', e.work_date) AS INTEGER) + 2) / 3)"),
    YEAR("Year", ColumnType.TEXT, "strftime('%Y', e.work_date)", "strftime('%Y', e.work_date)", "strftime('%Y', e.work_date)"),
    WEEKDAY("Weekday", ColumnType.TEXT,
            "CASE strftime('%w', e.work_date) WHEN '1' THEN 'Mon' WHEN '2' THEN 'Tue' WHEN '3' THEN 'Wed' "
                    + "WHEN '4' THEN 'Thu' WHEN '5' THEN 'Fri' WHEN '6' THEN 'Sat' ELSE 'Sun' END",
            "strftime('%w', e.work_date)",
            "((CAST(strftime('%w', e.work_date) AS INTEGER) + 6) % 7)"),
    BILLABLE("Billable", ColumnType.TEXT, "CASE e.billable WHEN 1 THEN 'yes' ELSE 'no' END", "e.billable", "1 - e.billable"),
    SOURCE("Source", ColumnType.TEXT, "e.source", "e.source", "e.source");

    private final String label;
    private final ColumnType type;
    private final String selectSql;
    private final String groupSql;
    private final List<String> sortSql;

    Dimension(String label, ColumnType type, String selectSql, String groupSql, String... sortSql) {
        this.label = label;
        this.type = type;
        this.selectSql = selectSql;
        this.groupSql = groupSql;
        this.sortSql = List.of(sortSql);
    }

    public String label() { return label; }
    public ColumnType type() { return type; }
    String selectSql() { return selectSql; }
    String groupSql() { return groupSql; }
    List<String> sortSql() { return sortSql; }
}
