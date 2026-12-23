# TimeTracker

Web-based time tracking with a self-contained SQLite database.

* **Users** track their own time with a start/stop timer or manual entries, or import entries from JSON files.
* **Admins** manage users, clients, projects and tasks.
* **Exporters** (and admins) use the dynamic analysis view. There they click together groupings, measures, filters
  and pivots, see a live preview, export to Excel, CSV, JSON or PDF, and save the query for later reuse.

Stack: Java 21, Spring Boot 3.5 (MVC, Security, Thymeleaf), **plain JDBC** against SQLite (no Hibernate/JPA, no
JdbcTemplate), HikariCP, Apache POI, OpenPDF, vanilla JavaScript. No Node build.

## Quick start

Requirements: JDK 21 and Maven 3.9+ (or use your IDE).

```bash
mvn package                     # builds and runs all tests
java -jar target/timetracker.jar
```

Open http://localhost:8080. On first start the application creates the database in `./data/timetracker.db` and an
`admin` account with a default password:

```
username: admin
password: change-me-please
```

You must change it at first login. Until you do, the default password is also printed in the log on every start.

**The default password is public.** If others can reach the server, set your own with
`--app.bootstrap.admin-password=...` (or `APP_BOOTSTRAP_ADMIN_PASSWORD`) before the first start.

### Try it with demo data

```bash
java -jar target/timetracker.jar --app.demo-data=true --app.data-dir=./demo-data
```

This loads 3 clients, 5 projects, about 1100 entries over the last 5 months, and the users
`alice`, `bob`, `clara` (role USER) and `erik` (USER + EXPORTER). All demo users have the password `demo-password`.
Demo data is only loaded into an empty database. Never enable it in production.

## Documentation

| Document | For |
|---|---|
| [docs/user-guide.md](docs/user-guide.md) | Everyone: tracking time, editing entries, JSON import |
| [docs/admin-guide.md](docs/admin-guide.md) | Admins: users, roles, clients/projects/tasks |
| [docs/analysis-guide.md](docs/analysis-guide.md) | Admins & exporters: analysis view, exports, saved exports |
| [docs/import-format.md](docs/import-format.md) | JSON import file format reference |
| [docs/operations.md](docs/operations.md) | Installation, configuration, backup, troubleshooting |
| [docs/architecture.md](docs/architecture.md) | Developers: code structure, database access, extending |

## Configuration (most important)

All settings can be given in `application.properties`, as `--key=value` arguments, or as environment variables
(`APP_DATA_DIR`, `APP_TIME_ZONE`, ...). See [docs/operations.md](docs/operations.md) for the full list.

| Property | Default | Meaning |
|---|---|---|
| `server.port` | `8080` (or `$PORT`) | HTTP port |
| `app.data-dir` | `./data` | Directory of the SQLite file |
| `app.time-zone` | `Europe/Vienna` | Zone for "now", timer start/stop and relative periods |
| `app.bootstrap.admin-password` | empty → `change-me-please` | Initial admin password (only used when no active admin exists) |
| `app.export.csv-delimiter` | `,` | Use `;` for German-locale Excel |

## Development

```bash
mvn test                      # ~120 tests, unit + integration (real SQLite in target/test-data)
mvn spring-boot:run -Dspring-boot.run.arguments="--app.demo-data=true"
```

Project layout:

```
src/main/java/org/timetracker/
  config/      properties, DataSource (Hikari + SQLite pragmas)
  db/          Db (thin JDBC helper), MigrationRunner, exceptions
  user/        users and roles, admin bootstrap
  catalog/     clients, projects, tasks
  time/        time entries, timer, week view, JSON import
  analysis/    query definition, SQL builder, pivot, saved queries
  export/      CSV / XLSX / JSON / PDF exporters
  security/    Spring Security config, login handling
  web/         MVC + REST controllers
src/main/resources/
  db/migration/   V{n}__*.sql schema migrations
  templates/      Thymeleaf pages
  static/         CSS, JS (time.js, analysis.js), import sample
```
