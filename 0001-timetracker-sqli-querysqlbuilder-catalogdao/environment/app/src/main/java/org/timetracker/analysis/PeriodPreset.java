package org.timetracker.analysis;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;

/**
 * Relative periods are resolved when the query runs, so a saved query "last month"
 * always means the month before the run date.
 */
public enum PeriodPreset {
    ALL_TIME("All time"),
    CUSTOM("Custom range"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("This week"),
    LAST_WEEK("Last week"),
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    THIS_QUARTER("This quarter"),
    LAST_QUARTER("Last quarter"),
    THIS_YEAR("This year"),
    LAST_YEAR("Last year"),
    LAST_7_DAYS("Last 7 days"),
    LAST_30_DAYS("Last 30 days"),
    LAST_90_DAYS("Last 90 days"),
    LAST_12_MONTHS("Last 12 months");

    private final String label;

    PeriodPreset(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Returns [from, to] inclusive. Either bound may be null meaning "open". */
    public DateRange resolve(LocalDate today, LocalDate customFrom, LocalDate customTo) {
        return switch (this) {
            case ALL_TIME -> new DateRange(null, null);
            case CUSTOM -> new DateRange(customFrom, customTo);
            case TODAY -> new DateRange(today, today);
            case YESTERDAY -> new DateRange(today.minusDays(1), today.minusDays(1));
            case THIS_WEEK -> {
                LocalDate mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new DateRange(mon, mon.plusDays(6));
            }
            case LAST_WEEK -> {
                LocalDate mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
                yield new DateRange(mon, mon.plusDays(6));
            }
            case THIS_MONTH -> new DateRange(today.withDayOfMonth(1), today.with(TemporalAdjusters.lastDayOfMonth()));
            case LAST_MONTH -> {
                LocalDate first = today.withDayOfMonth(1).minusMonths(1);
                yield new DateRange(first, first.with(TemporalAdjusters.lastDayOfMonth()));
            }
            case THIS_QUARTER -> quarter(today);
            case LAST_QUARTER -> quarter(today.minusMonths(3));
            case THIS_YEAR -> new DateRange(today.withDayOfYear(1), today.withMonth(12).withDayOfMonth(31));
            case LAST_YEAR -> new DateRange(today.minusYears(1).withDayOfYear(1), today.minusYears(1).withMonth(12).withDayOfMonth(31));
            case LAST_7_DAYS -> new DateRange(today.minusDays(6), today);
            case LAST_30_DAYS -> new DateRange(today.minusDays(29), today);
            case LAST_90_DAYS -> new DateRange(today.minusDays(89), today);
            case LAST_12_MONTHS -> new DateRange(today.minusMonths(12).plusDays(1), today);
        };
    }

    private static DateRange quarter(LocalDate day) {
        int q = day.get(IsoFields.QUARTER_OF_YEAR);
        LocalDate first = LocalDate.of(day.getYear(), (q - 1) * 3 + 1, 1);
        return new DateRange(first, first.plusMonths(3).minusDays(1));
    }

    public record DateRange(LocalDate from, LocalDate to) {
        @Override
        public String toString() {
            if (from == null && to == null) return "all dates";
            if (from == null) return "until " + to;
            if (to == null) return "from " + from;
            return from + " – " + to;
        }
    }
}
