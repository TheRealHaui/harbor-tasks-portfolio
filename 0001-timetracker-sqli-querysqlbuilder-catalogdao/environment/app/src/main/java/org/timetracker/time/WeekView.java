package org.timetracker.time;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record WeekView(LocalDate monday, List<TimeEntry> entries, Map<LocalDate, Long> dailyTotals, LocalDate today) {

    public List<LocalDate> days() {
        List<LocalDate> days = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            days.add(monday.plusDays(i));
        }
        return days;
    }

    public List<TimeEntry> entriesOn(LocalDate day) {
        return entries.stream().filter(e -> e.workDate().equals(day)).toList();
    }

    public long totalOn(LocalDate day) {
        return dailyTotals.getOrDefault(day, 0L);
    }

    public long weekTotal() {
        return dailyTotals.values().stream().mapToLong(Long::longValue).sum();
    }

    public LocalDate previousWeek() {
        return monday.minusWeeks(1);
    }

    public LocalDate nextWeek() {
        return monday.plusWeeks(1);
    }

    public boolean containsToday() {
        return !today.isBefore(monday) && !today.isAfter(monday.plusDays(6));
    }
}
