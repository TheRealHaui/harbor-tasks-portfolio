package org.timetracker.analysis;

import java.time.LocalDateTime;

public record SavedQuery(
        long id,
        long ownerId,
        String ownerName,
        String name,
        String description,
        boolean shared,
        String definitionJson,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime lastRunAt) {
}
