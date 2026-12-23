package org.timetracker.analysis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.timetracker.analysis.QueryDefinition.Direction;
import org.timetracker.analysis.QueryDefinition.Filters;
import org.timetracker.analysis.QueryDefinition.Mode;
import org.timetracker.analysis.QueryDefinition.SortSpec;
import org.timetracker.support.IntegrationTest;
import org.timetracker.time.TimeEntryService;
import org.timetracker.user.Role;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs generated SQL against a real SQLite database with a small, hand-checked data set:
 *
 * <pre>
 *  user   project              date        minutes  billable  description
 *  alice  ACME/Website/Backend 2026-11-02  120      yes       "API 100% done"
 *  alice  ACME/Website         2026-11-03   60      yes       "Review"
 *  alice  Internal/Admin       2026-11-03   30      no        "Mail"
 *  bob    ACME/Website/Backend 2026-11-02  240      yes       "API"
 *  bob    Globex/Website       2026-12-01   90      yes       "Kickoff"      (same project name, other client)
 *  bob    running timer        2026-12-15   -       -                       (never counted)
 * </pre>
 */
class AnalysisServiceTest extends IntegrationTest {

    @Autowired
    AnalysisService analysis;
    @Autowired
    TimeEntryService timeEntryService;

    long alice, bob, acmeWeb, globexWeb, admin, backend;

    @BeforeEach
    void setUp() {
        alice = data.user("alice", Role.USER);
        bob = data.user("bob", Role.USER);
        acmeWeb = data.project(data.client("ACME"), "Website", true);
        globexWeb = data.project(data.client("Globex"), "Website", true);
        admin = data.project(data.client("Internal"), "Admin", false);
        backend = data.task(acmeWeb, "Backend");

        data.entry(alice, acmeWeb, backend, LocalDate.of(2026, 11, 2), LocalTime.of(9, 0), 120, true, "API 100% done");
        data.entry(alice, acmeWeb, null, LocalDate.of(2026, 11, 3), LocalTime.of(9, 0), 60, true, "Review");
        data.entry(alice, admin, null, LocalDate.of(2026, 11, 3), null, 30, false, "Mail");
        data.entry(bob, acmeWeb, backend, LocalDate.of(2026, 11, 2), LocalTime.of(8, 0), 240, true, "API");
        data.entry(bob, globexWeb, null, LocalDate.of(2026, 12, 1), null, 90, true, "Kickoff");
        timeEntryService.startTimer(bob, acmeWeb, null, "running");
    }

    private static Filters period(PeriodPreset p) {
        return new Filters(p, null, null, null, null, null, null, null, null, null, null);
    }

    private static QueryDefinition agg(List<Dimension> dims, List<Measure> measures, Filters f) {
        return new QueryDefinition(Mode.AGGREGATE, dims, measures, null, null, f, null, null);
    }

    @Test
    void hoursPerProjectDoNotMixProjectsWithTheSameName() {
        QueryResult r = analysis.preview(agg(List.of(Dimension.PROJECT), List.of(Measure.HOURS, Measure.ENTRY_COUNT), null));

        assertThat(r.rows()).containsExactly(
                List.of("ACME / Website", 7.0, 3L),
                List.of("Globex / Website", 1.5, 1L),
                List.of("Internal / Admin", 0.5, 1L));
        assertThat(r.totals()).containsExactly("Total", 9.0, 5L);
        assertThat(r.truncated()).isFalse();
    }

    @Test
    void billableMeasuresAndPeriodFilter() {
        QueryResult r = analysis.preview(agg(List.of(Dimension.USER),
                List.of(Measure.HOURS, Measure.BILLABLE_HOURS, Measure.NON_BILLABLE_HOURS, Measure.BILLABLE_PERCENT, Measure.PERSON_DAYS),
                period(PeriodPreset.LAST_MONTH)));

        assertThat(r.rows()).containsExactly(
                List.of("Alice", 3.5, 3.0, 0.5, 85.7, 2L),
                List.of("Bob", 4.0, 4.0, 0.0, 100.0, 1L));
        assertThat(r.description()).anyMatch(l -> l.contains("2026-11-01 – 2026-11-30"));
    }

    @Test
    void taskDimensionShowsMissingTask() {
        Filters onlyAcme = new Filters(PeriodPreset.ALL_TIME, null, null, null, null, List.of(acmeWeb), null, null, null, null, null);
        QueryResult r = analysis.preview(agg(List.of(Dimension.CLIENT, Dimension.PROJECT, Dimension.TASK), List.of(Measure.HOURS), onlyAcme));
        assertThat(r.rows()).containsExactly(
                List.of("ACME", "Website", "(no task)", 1.0),
                List.of("ACME", "Website", "Backend", 6.0));
    }

    @Test
    void timeDimensions() {
        QueryResult byMonth = analysis.preview(agg(List.of(Dimension.MONTH), List.of(Measure.HOURS), null));
        assertThat(byMonth.rows()).containsExactly(List.of("2026-11", 7.5), List.of("2026-12", 1.5));

        QueryResult byWeek = analysis.preview(agg(List.of(Dimension.WEEK), List.of(Measure.HOURS), null));
        // 2026-11-02 is a Monday, 2026-12-01 a Tuesday
        assertThat(byWeek.rows()).containsExactly(List.of("2026-11-02", 7.5), List.of("2026-11-30", 1.5));

        QueryResult byWeekday = analysis.preview(agg(List.of(Dimension.WEEKDAY), List.of(Measure.ENTRY_COUNT), null));
        assertThat(byWeekday.rows()).containsExactly(List.of("Mon", 2L), List.of("Tue", 3L));

        QueryResult byQuarter = analysis.preview(agg(List.of(Dimension.QUARTER, Dimension.YEAR), List.of(Measure.ENTRY_COUNT), null));
        assertThat(byQuarter.rows()).containsExactly(List.of("2026-Q4", "2026", 5L));
    }

    @Test
    void sortByMeasureDescending() {
        QueryDefinition def = new QueryDefinition(Mode.AGGREGATE, List.of(Dimension.USER), List.of(Measure.HOURS), null, null, null,
                List.of(new SortSpec("HOURS", Direction.DESC)), null);
        assertThat(analysis.preview(def).rows()).extracting(r -> r.get(0)).containsExactly("Bob", "Alice");
    }

    @Test
    void minHoursFilter() {
        Filters f = new Filters(PeriodPreset.ALL_TIME, null, null, null, null, null, null, null, null, null, 2.0);
        QueryResult r = analysis.preview(agg(List.of(Dimension.PROJECT), List.of(Measure.HOURS), f));
        assertThat(r.rows()).extracting(x -> x.get(0)).containsExactly("ACME / Website");
        assertThat(r.totals()).isNull();
    }

    @Test
    void pivotUsersByMonth() {
        QueryDefinition def = new QueryDefinition(Mode.AGGREGATE, List.of(Dimension.USER, Dimension.MONTH), List.of(Measure.HOURS), null,
                Dimension.MONTH, null, null, null);
        QueryResult r = analysis.preview(def);
        assertThat(r.columns()).extracting(ResultColumn::label).containsExactly("User", "2026-11", "2026-12", "Total");
        assertThat(r.rows()).containsExactly(
                java.util.Arrays.asList("Alice", 3.5, null, 3.5),
                java.util.Arrays.asList("Bob", 4.0, 1.5, 5.5));
        assertThat(r.totals()).containsExactly("Total", 7.5, 1.5, 9.0);
    }

    @Test
    void detailListWithTotals() {
        QueryDefinition def = new QueryDefinition(Mode.DETAIL, null, null,
                List.of(DetailColumn.DATE, DetailColumn.USER, DetailColumn.PROJECT, DetailColumn.START, DetailColumn.HOURS,
                        DetailColumn.DURATION, DetailColumn.BILLABLE),
                null, new Filters(PeriodPreset.ALL_TIME, null, null, List.of(alice), null, null, null, null, null, null, null),
                null, null);
        QueryResult r = analysis.preview(def);
        assertThat(r.rows()).hasSize(3);
        // newest first
        assertThat(r.rows().get(0).get(0)).isEqualTo("2026-11-03");
        assertThat(r.rows()).anySatisfy(row -> assertThat(row).containsExactly("2026-11-02", "Alice", "Website", "09:00", 2.0, "2:00", "yes"));
        assertThat(r.totals()).containsExactly("Total (3 entries)", null, null, null, 3.5, "3:30", null);
    }

    @Test
    void previewIsLimitedAndFlagsTruncation() {
        for (int i = 0; i < 60; i++) {
            data.entry(alice, acmeWeb, null, LocalDate.of(2026, 1, 1).plusDays(i), null, 10, true, null);
        }
        QueryDefinition def = new QueryDefinition(Mode.DETAIL, null, null, List.of(DetailColumn.DATE), null, null, null, null);
        QueryResult preview = analysis.preview(def);
        assertThat(preview.rows()).hasSize(50); // app.analysis.preview-limit in tests
        assertThat(preview.truncated()).isTrue();
        assertThat(analysis.runForExport(def).rows()).hasSize(65);
    }

    @Test
    void emptyResult() {
        Filters f = new Filters(PeriodPreset.CUSTOM, LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 31),
                null, null, null, null, null, null, null, null);
        QueryResult r = analysis.preview(agg(List.of(Dimension.USER), List.of(Measure.HOURS), f));
        assertThat(r.rows()).isEmpty();
        assertThat(r.totals()).containsExactly("Total", null);
    }
}
