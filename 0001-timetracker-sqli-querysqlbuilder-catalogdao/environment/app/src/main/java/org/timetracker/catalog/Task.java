package org.timetracker.catalog;

public record Task(long id, long projectId, String name, boolean active) {
}
