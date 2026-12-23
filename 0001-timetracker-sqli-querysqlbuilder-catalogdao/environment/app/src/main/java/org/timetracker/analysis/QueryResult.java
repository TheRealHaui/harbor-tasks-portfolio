package org.timetracker.analysis;

import java.util.List;

/**
 * Tabular result, used by the preview (as JSON) and all exporters.
 * Values are what SQLite returns: String, Long, Double or null. DATE columns hold yyyy-MM-dd strings.
 *
 * @param totals     totals row aligned with columns, or null
 * @param truncated  more rows exist than were returned (row limit hit)
 * @param description human readable summary of the query (period, filters, ...)
 */
public record QueryResult(
        List<ResultColumn> columns,
        List<List<Object>> rows,
        List<Object> totals,
        boolean truncated,
        List<String> description) {
}
