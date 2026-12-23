package org.timetracker.web;

import org.timetracker.common.ValidationException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

/** Parsing helpers for plain HTML form values. */
final class FormUtil {

    private FormUtil() {
    }

    static LocalDate date(String s, String field) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException(field + ": invalid date '" + s + "'");
        }
    }

    static LocalTime time(String s, String field) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        if (t.matches("\\d:\\d\\d")) {
            t = "0" + t;
        }
        try {
            return LocalTime.parse(t);
        } catch (DateTimeParseException e) {
            throw new ValidationException(field + ": invalid time '" + s + "', use HH:mm");
        }
    }

    static Long id(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException("Invalid id '" + s + "'");
        }
    }

    /** "" = null (default), "true", "false". */
    static Boolean triState(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return Boolean.parseBoolean(s);
    }
}
