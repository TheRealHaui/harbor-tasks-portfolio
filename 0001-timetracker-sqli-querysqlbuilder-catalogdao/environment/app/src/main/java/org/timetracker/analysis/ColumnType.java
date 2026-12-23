package org.timetracker.analysis;

public enum ColumnType {
    TEXT, INTEGER, DECIMAL, DATE, TIME;

    public boolean numeric() {
        return this == INTEGER || this == DECIMAL;
    }
}
