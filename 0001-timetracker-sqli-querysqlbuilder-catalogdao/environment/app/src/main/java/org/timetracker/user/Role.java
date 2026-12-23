package org.timetracker.user;

public enum Role {
    /** Tracks own time. */
    USER,
    /** Manages users, clients, projects, tasks. Has access to analysis/export. */
    ADMIN,
    /** Access to the analysis view and exports. */
    EXPORTER;

    public String authority() {
        return "ROLE_" + name();
    }
}
