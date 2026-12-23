package org.timetracker.time;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * What a user (or an import) provides for a manual entry. Either start+end or a
 * duration must be present. billable == null means "use the project default".
 */
public record EntryInput(
        Long projectId,
        Long taskId,
        LocalDate workDate,
        LocalTime start,
        LocalTime end,
        Long durationSec,
        String description,
        Boolean billable) {
}
