package org.timetracker.db;

/** Thrown when a UNIQUE constraint is violated. */
public class DuplicateKeyException extends DbException {
    public DuplicateKeyException(String message, Throwable cause) {
        super(message, cause);
    }
}
