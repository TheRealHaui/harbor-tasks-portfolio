package org.timetracker.web;

import org.springframework.stereotype.Component;
import org.timetracker.common.Durations;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

/** Formatting helpers for templates, used as ${@fmt.hm(seconds)}. */
@Component("fmt")
public class ViewHelpers {

    public String hm(Long seconds) {
        return seconds == null ? "" : Durations.hm(seconds);
    }

    public String weekday(LocalDate d) {
        return d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
    }
}
