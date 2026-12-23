package org.timetracker.time;

import java.util.List;

/**
 * @param batchId  id of the created batch, null for a dry run or when nothing was imported
 * @param total    entries found in the file
 * @param totalSeconds sum of durations of all valid entries
 */
public record ImportResult(Long batchId, boolean dryRun, int total, long totalSeconds, List<String> errors) {

    public boolean ok() {
        return errors.isEmpty();
    }
}
