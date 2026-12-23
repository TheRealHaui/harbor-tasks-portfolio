package org.timetracker.time;

import java.time.LocalDateTime;

public record ImportBatch(long id, long userId, String fileName, int entryCount, LocalDateTime importedAt) {
}
