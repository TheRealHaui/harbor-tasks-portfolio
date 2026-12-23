package org.timetracker.db;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/** Storage format for timestamps: second precision ISO local date-time. */
public final class Dates {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private Dates() {
    }

    public static String format(LocalDateTime t) {
        return t == null ? null : t.truncatedTo(ChronoUnit.SECONDS).format(FMT);
    }

    public static LocalDateTime parse(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return LocalDateTime.parse(s);
    }
}
