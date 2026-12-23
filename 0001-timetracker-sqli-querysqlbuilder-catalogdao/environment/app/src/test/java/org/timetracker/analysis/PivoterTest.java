package org.timetracker.analysis;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PivoterTest {

    private static final List<ResultColumn> LONG = List.of(
            new ResultColumn("USER", "User", ColumnType.TEXT),
            new ResultColumn("WEEKDAY", "Weekday", ColumnType.TEXT),
            new ResultColumn("__PIVOT_SORT", "", ColumnType.TEXT),
            new ResultColumn("HOURS", "Hours", ColumnType.DECIMAL));

    private static List<Object> row(Object... v) {
        return new ArrayList<>(Arrays.asList(v));
    }

    @Test
    void pivotsWithTotalsAndOrdersColumnsBySortKey() {
        List<List<Object>> rows = List.of(
                row("Alice", "Tue", 1L, 2.5),
                row("Alice", "Mon", 0L, 1.0),
                row("Bob", "Sun", 6L, 4.25));

        Pivoter.PivotResult r = Pivoter.pivot(LONG, rows, Measure.HOURS, 100);

        assertThat(r.columns()).extracting(ResultColumn::label).containsExactly("User", "Mon", "Tue", "Sun", "Total");
        assertThat(r.rows()).containsExactly(
                row("Alice", 1.0, 2.5, null, 3.5),
                row("Bob", null, null, 4.25, 4.25));
        assertThat(r.totals()).containsExactly("Total", 1.0, 2.5, 4.25, 7.75);
        assertThat(r.truncated()).isFalse();
    }

    @Test
    void nonAdditiveMeasureHasNoTotals() {
        List<List<Object>> rows = List.of(row("Alice", "Mon", 0L, 1.0));
        Pivoter.PivotResult r = Pivoter.pivot(LONG, rows, Measure.AVG_ENTRY_HOURS, 100);
        assertThat(r.columns()).extracting(ResultColumn::key).doesNotContain("TOTAL");
        assertThat(r.totals()).isNull();
    }

    @Test
    void rowLimit() {
        List<List<Object>> rows = List.of(row("A", "Mon", 0L, 1.0), row("B", "Mon", 0L, 1.0), row("C", "Mon", 0L, 1.0));
        Pivoter.PivotResult r = Pivoter.pivot(LONG, rows, Measure.HOURS, 2);
        assertThat(r.rows()).hasSize(2);
        assertThat(r.truncated()).isTrue();
        assertThat(r.totals()).isNull();
    }

    @Test
    void addKeepsIntegersAndRoundsDecimals() {
        assertThat(Pivoter.add(2L, 3L)).isEqualTo(5L);
        assertThat(Pivoter.add(0.1, 0.2)).isEqualTo(0.3);
        assertThat(Pivoter.add(null, 1L)).isEqualTo(1L);
    }
}
