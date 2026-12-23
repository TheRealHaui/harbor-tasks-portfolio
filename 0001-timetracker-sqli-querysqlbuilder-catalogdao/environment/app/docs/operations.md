# Operations

## Requirements

* Java 21 (JRE is enough to run)
* About 256 MB RAM. Large Excel exports need more; give it `-Xmx512m` if you export 100k rows.
* A writable directory for the database

## Running

```bash
java -jar timetracker.jar --app.data-dir=/var/lib/timetracker
```

### systemd example

```ini
# /etc/systemd/system/timetracker.service
[Unit]
Description=TimeTracker
After=network.target

[Service]
User=timetracker
WorkingDirectory=/opt/timetracker
ExecStart=/usr/bin/java -Xmx512m -jar /opt/timetracker/timetracker.jar
Environment=APP_DATA_DIR=/var/lib/timetracker
Environment=SERVER_PORT=8080
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

### Reverse proxy / HTTPS

Run it behind nginx, Apache or Traefik with TLS. Passwords are sent in the login form, so **never run without
HTTPS outside a trusted network**. Set

```properties
server.forward-headers-strategy=native
server.servlet.session.cookie.secure=true
```

so that redirects and cookies use https.

## Configuration reference

| Property | Default | Description |
|---|---|---|
| `server.port` | `8080` | HTTP port (`PORT` env variable works too) |
| `server.servlet.session.timeout` | `8h` | Idle session timeout |
| `app.data-dir` | `./data` | Directory of the database file, created if missing |
| `app.db-file` | `timetracker.db` | Database file name |
| `app.time-zone` | `Europe/Vienna` | Time zone for timer timestamps and relative periods. **Don't change it once data exists.** Stored times are local times without a zone. |
| `app.bootstrap.admin-password` | empty | Password of the initial `admin` user. Empty: the public default `change-me-please`, logged on every start until it is changed. Only used when no active admin exists. |
| `app.demo-data` | `false` | Load demo data into an empty database |
| `app.analysis.preview-limit` | `500` | Max rows in the browser preview |
| `app.analysis.export-limit` | `100000` | Max rows in an export |
| `app.export.csv-delimiter` | `,` | CSV delimiter (`;` or `\t` also work) |
| `app.import.max-entries` | `5000` | Max entries per JSON import |
| `app.security.bcrypt-strength` | `12` | BCrypt cost factor for password hashes |
| `spring.servlet.multipart.max-file-size` | `5MB` | Max import file size |

Environment variable form: upper case, `.` and `-` become `_`, for example `APP_DATA_DIR`,
`APP_EXPORT_CSV_DELIMITER`.

## Database

* SQLite, single file `<data-dir>/timetracker.db`, plus `-wal` and `-shm` files while running (WAL mode).
* Foreign keys are enforced. The busy timeout is 10 s. Writes are serialized by SQLite, which is fine for
  teams of up to a few hundred users.
* Schema migrations are applied automatically at startup (`src/main/resources/db/migration/V{n}__*.sql`). The
  applied version is recorded in the table `schema_version`.

### Backup

Do **not** just copy the `.db` file while the application is running (the WAL file could be missing). Use one
of these:

```bash
# online backup with the sqlite3 CLI (consistent, works while running)
sqlite3 /var/lib/timetracker/timetracker.db ".backup '/backup/timetracker-$(date +%F).db'"

# or stop the service, copy the directory, start again
systemctl stop timetracker && cp -a /var/lib/timetracker /backup/tt-$(date +%F) && systemctl start timetracker
```

To restore: stop the service, replace `timetracker.db` (and delete stale `-wal`/`-shm` files), start.

### Useful SQL

```sql
-- who is an admin
SELECT u.username, u.active FROM app_user u JOIN user_role r ON r.user_id = u.id WHERE r.role = 'ADMIN';

-- currently running timers
SELECT u.username, e.start_time FROM time_entry e JOIN app_user u ON u.id = e.user_id WHERE e.duration_sec IS NULL;
```

## Locked out: no working admin

Passwords are stored as hashes and cannot be read back. If another admin can still log in, let them reset the
password under **Users**. Otherwise stop the application, make a backup, and either

* reactivate an admin whose password you know: `UPDATE app_user SET active = 1 WHERE username = 'admin';`, or
* let the application create a fresh one. Retire the old `admin` and deactivate all other admins:

  ```sql
  UPDATE app_user SET username = 'admin-old' WHERE username = 'admin';
  UPDATE app_user SET active = 0 WHERE id IN (SELECT user_id FROM user_role WHERE role = 'ADMIN');
  ```

  Both statements are needed: a new `admin` is only created if the name is free **and** no active admin exists.
  Then start with `--app.bootstrap.admin-password=<new password>`. Without it, the public default password is
  used (see [Security notes](#security-notes)). Time entries stay with `admin-old`. Reactivate the other admins
  under **Users** afterwards.

## Logging

Standard Spring Boot logging to stdout. Logins, exports (user, title, format, rows) and the initial admin
creation are logged at INFO/WARN. Set `logging.level.org.timetracker.analysis=DEBUG` to log the generated
analysis SQL and timings.

## Security notes

* Passwords are stored as BCrypt hashes. Minimum length 10.
* The default admin password is public. Until the first login, anyone who can reach the server can log in as
  `admin` and set a new password. Set `app.bootstrap.admin-password` **before the first start** on any server
  that others can reach.
* CSRF protection is on for all forms and API calls.
* Users only see and change their own time entries. Only ADMIN/EXPORTER can access analysis, export and the
  `/api/analysis/**` endpoints. Only ADMIN can access `/admin/**`.
* The analysis SQL is built from a fixed whitelist of fragments. All user values are bound as parameters.
* There is no login throttling. If the application is reachable from the internet, add rate limiting at the
  reverse proxy (for example nginx `limit_req` on `/login`).
* Role changes and deactivation take effect at the next login, or after the session expires.

## Known limitations

* Single time zone for the whole installation.
* Entries cannot span midnight; long timers are booked on their start day.
* No approval/locking of past periods, no per-project permissions, no rates or invoicing.
* PDF export is capped at 5000 rows (use Excel/CSV for more).
