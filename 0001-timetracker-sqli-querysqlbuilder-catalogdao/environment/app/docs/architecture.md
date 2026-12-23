# Architecture (developer notes)

A Spring Boot application, server-rendered with Thymeleaf. The analysis page is a small vanilla-JS application
that talks to a JSON API.

```
Browser ──► web/*Controller ──► *Service ──► *Dao ──► Db (plain JDBC) ──► SQLite
                │                     │
                │                     └─► analysis/QuerySqlBuilder (SQL generation, no DB access)
                └─► export/*Exporter (CSV, XLSX, JSON, PDF)
```

## Database access: plain JDBC

No ORM and no JdbcTemplate (its auto-configuration is excluded in `application.properties`).

* `db.Db` is a small helper (~150 lines): `query`, `queryOne`, `insert` (uses `INSERT … RETURNING id`), `update`,
  parameter binding (`LocalDate`, `LocalDateTime`, enums, booleans) and SQLite error translation
  (`DuplicateKeyException` for UNIQUE violations).
* Connections come from `DataSourceUtils.getConnection()`, so DAO calls join Spring transactions:
  `@Transactional` on service methods, or `TransactionTemplate` where the code needs control (JSON import:
  roll back on errors or dry run).
* DAOs (`UserDao`, `CatalogDao`, `TimeEntryDao`, `ImportBatchDao`, `SavedQueryDao`) contain the SQL as plain
  strings and map `ResultSet`s by hand into records/classes.
* SQLite pragmas are set via the JDBC URL in `config.DataSourceConfig`: `foreign_keys=true`,
  `journal_mode=WAL`, `busy_timeout=10000`.

### Data types in SQLite

| Java | Column | Format |
|---|---|---|
| `LocalDate` | TEXT | `2026-12-15` |
| `LocalDateTime` | TEXT | `2026-12-15T09:30:00` (local time in `app.time-zone`) |
| `boolean` | INTEGER | 0/1 with CHECK constraint |
| durations | INTEGER | seconds (`duration_sec`), NULL = timer running |

ISO text sorts correctly as text, which the range queries and the overlap check rely on.

### Migrations

`db.MigrationRunner` runs `classpath:db/migration/V{n}__description.sql` in version order. Each file runs in its
own transaction and is recorded in `schema_version`. Statements are split at `;` at the end of a line, so
`CREATE TRIGGER … BEGIN … END;` is not supported. To change the schema, add a new file (`V2__add_xyz.sql`) and
never edit an applied one.

## Schema

```
app_user ─┬─< user_role
          ├─< time_entry >── project >── client
          │        └──────> task ──> project
          ├─< import_batch ─< time_entry (ON DELETE CASCADE → "undo import")
          └─< saved_query (definition_json)
```

Notable constraints:

* `ux_time_entry_running`: a partial unique index on `time_entry(user_id) WHERE duration_sec IS NULL`, so there
  is at most one running timer per user, even with double clicks.
* `COLLATE NOCASE` on usernames and catalog names gives case-insensitive uniqueness and lookups.

## Time tracking (`time` package)

* `TimeEntryService` holds all business rules (validation, overlap, ownership, timer). The controllers only
  parse form input into `EntryInput`.
* `JsonImportService` parses with Jackson (`FAIL_ON_UNKNOWN_PROPERTIES` on), resolves names to IDs with a
  per-run cache, and calls `TimeEntryService.createImported` for each entry inside one transaction.
* Time comes from an injected `java.time.Clock` (zone = `app.time-zone`). Tests replace it with `MutableClock`.

## Analysis (`analysis` package)

1. The browser sends a `QueryDefinition` (JSON): mode, dimensions, measures, columns, pivot, filters, sort, limit.
2. `QuerySqlBuilder` validates it and builds SQL from the fragments in the enums `Dimension`, `Measure` and
   `DetailColumn`. **No user input is ever concatenated into SQL.** Sort fields are matched against the
   enums, and IDs, dates, search text and limits are bound parameters. `QuerySqlBuilderTest` checks this.
3. `AnalysisService` runs the SQL through `Db`, reads rows generically (`List<Object>`), runs a second query for
   the totals row, and for pivots hands the "long" result to `Pivoter`, which turns it into a cross table in
   memory.
4. `QueryResult` (columns + rows + totals + description) is returned as JSON for the preview, or passed to an
   `Exporter`.

Saved queries store the `QueryDefinition` as JSON in `saved_query.definition_json`. **Renaming enum constants
breaks existing saved queries.** Add new constants and keep the old ones, or write a data migration.

### Adding a new dimension (example)

1. Add a constant to `Dimension` with label, type, select/group/sort SQL. Use only columns of the aliases
   `e` (time_entry), `u` (app_user), `p` (project), `c` (client), `t` (task).
2. If it should be usable as a pivot with a non-trivial sort order, extend `QuerySqlBuilder.pivotSortKey`.
3. Add a test in `AnalysisServiceTest` with hand-checked numbers.

The UI picks it up automatically from `/api/analysis/metadata`.

## Exports (`export` package)

One `Exporter` bean per format, collected by `ExportService`. Exports are built in memory (`byte[]`) and sent as a
download. XLSX uses POI's streaming `SXSSFWorkbook`. Up to 100k rows is fine. For much larger exports, switch to
streaming the response.

## Security (`security` package)

* Form login, session-based. `AppUserPrincipal` carries id, display name and roles. The password hash is erased
  after authentication.
* URL rules in `SecurityConfig`. `/api/**` returns 401 instead of redirecting to the login page.
* `MustChangePasswordFilter` blocks everything except the password page while the session flag set by
  `LoginSuccessHandler` is present.
* Entry ownership is checked in `TimeEntryService.get` (foreign entries are reported as "not found").

## Tests

`mvn test` runs unit tests (builder, pivot, durations, periods, exporters, migration runner) and integration
tests (`support.IntegrationTest`: a real Spring context with a real SQLite file under `target/test-data`; tables
are emptied before each test). `WebSecurityTest` covers the role matrix, CSRF, the forced password change and
the main HTTP flows with MockMvc.
