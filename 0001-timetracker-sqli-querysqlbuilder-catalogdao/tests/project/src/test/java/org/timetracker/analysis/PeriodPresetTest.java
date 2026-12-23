package org.timetracker.analysis;

import org.junit.jupiter.api.Test;
import org.timetracker.analysis.PeriodPreset.DateRange;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class PeriodPresetTest {

    // a Tuesday
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private static DateRange r(PeriodPreset p) {
        return p.resolve(TODAY, null, null);
    }

    @Test
    void weeks() {
        assertThat(r(PeriodPreset.THIS_WEEK)).isEqualTo(new DateRange(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20)));
        assertThat(r(PeriodPreset.LAST_WEEK)).isEqualTo(new DateRange(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13)));
    }

    @Test
    void weekStartingOnSunday() {
        LocalDate sunday = LocalDate.of(2026, 12, 20);
        assertThat(PeriodPreset.THIS_WEEK.resolve(sunday, null, null).from()).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void months() {
        assertThat(r(PeriodPreset.THIS_MONTH)).isEqualTo(new DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
        assertThat(r(PeriodPreset.LAST_MONTH)).isEqualTo(new DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
        // March 31st -> last month is February
        assertThat(PeriodPreset.LAST_MONTH.resolve(LocalDate.of(2027, 3, 31), null, null))
                .isEqualTo(new DateRange(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28)));
    }

    @Test
    void quarters() {
        assertThat(r(PeriodPreset.THIS_QUARTER)).isEqualTo(new DateRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31)));
        assertThat(r(PeriodPreset.LAST_QUARTER)).isEqualTo(new DateRange(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30)));
        assertThat(PeriodPreset.LAST_QUARTER.resolve(LocalDate.of(2027, 2, 10), null, null))
                .isEqualTo(new DateRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31)));
    }

    @Test
    void years() {
        assertThat(r(PeriodPreset.THIS_YEAR)).isEqualTo(new DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)));
        assertThat(r(PeriodPreset.LAST_YEAR)).isEqualTo(new DateRange(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31)));
    }

    @Test
    void rollingRangesIncludeToday() {
        assertThat(r(PeriodPreset.LAST_7_DAYS)).isEqualTo(new DateRange(LocalDate.of(2026, 12, 9), TODAY));
        assertThat(r(PeriodPreset.LAST_30_DAYS).from()).isEqualTo(LocalDate.of(2026, 11, 16));
        assertThat(r(PeriodPreset.LAST_12_MONTHS)).isEqualTo(new DateRange(LocalDate.of(2025, 12, 16), TODAY));
    }

    @Test
    void customAndAllTime() {
        LocalDate a = LocalDate.of(2026, 1, 1);
        assertThat(PeriodPreset.CUSTOM.resolve(TODAY, a, null)).isEqualTo(new DateRange(a, null));
        assertThat(r(PeriodPreset.ALL_TIME)).isEqualTo(new DateRange(null, null));
    }
}
