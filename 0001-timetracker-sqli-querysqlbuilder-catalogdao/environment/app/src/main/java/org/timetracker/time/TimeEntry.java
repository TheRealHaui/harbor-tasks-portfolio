package org.timetracker.time;

import org.timetracker.common.Durations;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A time entry as shown in the UI, with client/project/task names joined in. */
public record TimeEntry(
        long id,
        long userId,
        long projectId,
        Long taskId,
        LocalDate workDate,
        LocalDateTime startTime,
        LocalDateTime endTime,
        Long durationSec,
        String description,
        boolean billable,
        EntrySource source,
        Long importBatchId,
        String clientName,
        String projectName,
        String taskName) {

    public boolean running() {
        return durationSec == null;
    }

    public String durationLabel() {
        return running() ? "running" : Durations.hm(durationSec);
    }

    public String projectLabel() {
        return clientName + " / " + projectName + (taskName == null ? "" : " / " + taskName);
    }
}
