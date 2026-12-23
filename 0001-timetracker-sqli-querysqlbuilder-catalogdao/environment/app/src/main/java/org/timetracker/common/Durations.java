package org.timetracker.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Durations {

    // accepts "1:30", "1h30m", "1h", "45m", "1.5", "1,5" (hours), "90m"
    private static final Pattern HM = Pattern.compile("^(\\d{1,2}):(\\d{2})$");
    private static final Pattern H_M = Pattern.compile("^(?:(\\d+)\\s*h)?\\s*(?:(\\d+)\\s*m(?:in)?)?$");
    private static final Pattern DECIMAL = Pattern.compile("^\\d+(?:[.,]\\d+)?$");

    private Durations() {
    }

    /** Formats seconds as H:MM. Null-safe. */
    public static String hm(Long seconds) {
        if (seconds == null) {
            return "";
        }
        long minutes = seconds / 60;
        return String.format("%d:%02d", minutes / 60, minutes % 60);
    }

    public static BigDecimal hours(long seconds) {
        return BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(3600), 2, RoundingMode.HALF_UP);
    }

    /**
     * Parses user input into seconds. Returns null for blank input.
     *
     * @throws ValidationException if the format is not recognised
     */
    public static Long parseToSeconds(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String s = input.trim().toLowerCase();
        Matcher m = HM.matcher(s);
        if (m.matches()) {
            int min = Integer.parseInt(m.group(2));
            if (min >= 60) {
                throw new ValidationException("Invalid duration: " + input);
            }
            return Integer.parseInt(m.group(1)) * 3600L + min * 60L;
        }
        if (DECIMAL.matcher(s).matches()) {
            BigDecimal h = new BigDecimal(s.replace(',', '.'));
            return h.multiply(BigDecimal.valueOf(3600)).setScale(0, RoundingMode.HALF_UP).longValueExact();
        }
        m = H_M.matcher(s);
        if (m.matches() && (m.group(1) != null || m.group(2) != null)) {
            long h = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
            long min = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
            return h * 3600 + min * 60;
        }
        throw new ValidationException("Invalid duration '" + input + "'. Use e.g. 1:30, 1.5 or 1h30m");
    }
}
