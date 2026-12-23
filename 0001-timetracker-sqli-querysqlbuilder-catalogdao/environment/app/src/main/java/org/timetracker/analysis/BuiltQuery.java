package org.timetracker.analysis;

import java.util.List;

/**
 * Output of {@link QuerySqlBuilder}: SQL plus bound parameters, ready for plain JDBC.
 *
 * @param columns      result columns of the main query (for pivot: row dims, pivot value, pivot sort key, measure)
 * @param fetchLimit   the LIMIT that was put into the SQL (one more than the requested rows to detect truncation),
 *                     0 when no LIMIT is used (pivot - rows are limited after pivoting)
 * @param totalsSql    query for the totals row, null if there is none
 */
public record BuiltQuery(
        QueryDefinition definition,
        String sql,
        List<Object> params,
        List<ResultColumn> columns,
        int rowLimit,
        int fetchLimit,
        String totalsSql,
        List<Object> totalsParams,
        PeriodPreset.DateRange range) {

    public boolean pivot() {
        return definition.pivot() != null;
    }
}
