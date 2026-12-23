-- Initial schema for TimeTracker.
-- Timestamps are stored as ISO-8601 text in the configured application time zone
-- (app.time-zone), e.g. 2026-12-15T09:30:00. Dates as yyyy-MM-dd.

CREATE TABLE app_user (
    id                   INTEGER PRIMARY KEY AUTOINCREMENT,
    username             TEXT    NOT NULL COLLATE NOCASE UNIQUE,
    display_name         TEXT    NOT NULL,
    email                TEXT,
    password_hash        TEXT    NOT NULL,
    active               INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
    must_change_password INTEGER NOT NULL DEFAULT 0 CHECK (must_change_password IN (0, 1)),
    created_at           TEXT    NOT NULL,
    last_login_at        TEXT
);

CREATE TABLE user_role (
    user_id INTEGER NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    role    TEXT    NOT NULL CHECK (role IN ('USER', 'ADMIN', 'EXPORTER')),
    PRIMARY KEY (user_id, role)
);

CREATE TABLE client (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name       TEXT    NOT NULL COLLATE NOCASE UNIQUE,
    active     INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
    created_at TEXT    NOT NULL
);

CREATE TABLE project (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    client_id        INTEGER NOT NULL REFERENCES client (id),
    name             TEXT    NOT NULL COLLATE NOCASE,
    code             TEXT,
    billable_default INTEGER NOT NULL DEFAULT 1 CHECK (billable_default IN (0, 1)),
    active           INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
    created_at       TEXT    NOT NULL,
    UNIQUE (client_id, name)
);

CREATE TABLE task (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id INTEGER NOT NULL REFERENCES project (id),
    name       TEXT    NOT NULL COLLATE NOCASE,
    active     INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
    created_at TEXT    NOT NULL,
    UNIQUE (project_id, name)
);

CREATE TABLE import_batch (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id     INTEGER NOT NULL REFERENCES app_user (id),
    file_name   TEXT,
    entry_count INTEGER NOT NULL,
    imported_at TEXT    NOT NULL
);

CREATE TABLE time_entry (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id         INTEGER NOT NULL REFERENCES app_user (id),
    project_id      INTEGER NOT NULL REFERENCES project (id),
    task_id         INTEGER REFERENCES task (id),
    work_date       TEXT    NOT NULL,
    start_time      TEXT,
    end_time        TEXT,
    -- NULL while a timer is running
    duration_sec    INTEGER CHECK (duration_sec IS NULL OR duration_sec >= 0),
    description     TEXT,
    billable        INTEGER NOT NULL DEFAULT 1 CHECK (billable IN (0, 1)),
    source          TEXT    NOT NULL CHECK (source IN ('TIMER', 'MANUAL', 'IMPORT')),
    import_batch_id INTEGER REFERENCES import_batch (id) ON DELETE CASCADE,
    created_at      TEXT    NOT NULL,
    updated_at      TEXT    NOT NULL
);

-- at most one running timer per user
CREATE UNIQUE INDEX ux_time_entry_running ON time_entry (user_id) WHERE duration_sec IS NULL;
CREATE INDEX ix_time_entry_user_date ON time_entry (user_id, work_date);
CREATE INDEX ix_time_entry_date ON time_entry (work_date);
CREATE INDEX ix_time_entry_project ON time_entry (project_id);
CREATE INDEX ix_time_entry_task ON time_entry (task_id);

CREATE TABLE saved_query (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    owner_id        INTEGER NOT NULL REFERENCES app_user (id),
    name            TEXT    NOT NULL,
    description     TEXT,
    shared          INTEGER NOT NULL DEFAULT 0 CHECK (shared IN (0, 1)),
    definition_json TEXT    NOT NULL,
    created_at      TEXT    NOT NULL,
    updated_at      TEXT    NOT NULL,
    last_run_at     TEXT,
    UNIQUE (owner_id, name)
);
