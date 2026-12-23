package org.timetracker.catalog;

public record Project(long id, long clientId, String clientName, String name, String code,
                      boolean billableDefault, boolean active, boolean clientActive) {

    public String label() {
        return clientName + " / " + name + (code == null || code.isBlank() ? "" : " (" + code + ")");
    }

    /** Usable for new bookings. */
    public boolean bookable() {
        return active && clientActive;
    }
}
