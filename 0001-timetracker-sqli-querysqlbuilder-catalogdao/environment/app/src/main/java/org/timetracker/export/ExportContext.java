package org.timetracker.export;

import org.timetracker.analysis.QueryDefinition;

import java.time.LocalDateTime;

/** Meta information written into exports (title, who, when). */
public record ExportContext(String title, String generatedBy, LocalDateTime generatedAt, QueryDefinition definition) {
}
