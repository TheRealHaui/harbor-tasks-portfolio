package org.timetracker.db;

/** Unchecked wrapper for SQLExceptions. */
public class DbException extends RuntimeException {
    public DbException(String message, Throwable cause) {
        super(message, cause);
    }
}
