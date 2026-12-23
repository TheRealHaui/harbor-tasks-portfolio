package org.timetracker.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DurationsTest {

    @ParameterizedTest
    @CsvSource({
            "1:30, 5400",
            "0:05, 300",
            "10:00, 36000",
            "1.5, 5400",
            "'1,25', 4500",
            "2, 7200",
            "1h30m, 5400",
            "1h, 3600",
            "45m, 2700",
            "45min, 2700",
            "90m, 5400",
            "' 2h 15m ', 8100"
    })
    void parses(String input, long expected) {
        assertThat(Durations.parseToSeconds(input)).isEqualTo(expected);
    }

    @Test
    void blankIsNull() {
        assertThat(Durations.parseToSeconds(null)).isNull();
        assertThat(Durations.parseToSeconds("  ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1:75", "1:3", "-1", "h", "1.2.3"})
    void rejectsGarbage(String input) {
        assertThatThrownBy(() -> Durations.parseToSeconds(input)).isInstanceOf(ValidationException.class);
    }

    @Test
    void formats() {
        assertThat(Durations.hm(0L)).isEqualTo("0:00");
        assertThat(Durations.hm(5400L)).isEqualTo("1:30");
        assertThat(Durations.hm(59L)).isEqualTo("0:00");
        assertThat(Durations.hm(36000L + 61)).isEqualTo("10:01");
        assertThat(Durations.hm((Long) null)).isEmpty();
        assertThat(Durations.hours(5400)).isEqualByComparingTo(new BigDecimal("1.50"));
        assertThat(Durations.hours(100)).isEqualByComparingTo(new BigDecimal("0.03"));
    }
}
