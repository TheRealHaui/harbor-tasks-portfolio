package org.timetracker.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MigrationRunnerTest {

    @TempDir
    Path dir;

    private SQLiteDataSource dataSource() {
        SQLiteDataSource ds = new SQLiteDataSource();
        ds.setUrl("jdbc:sqlite:" + dir.resolve("m.db") + "?foreign_keys=true");
        return ds;
    }

    @Test
    void appliesMigrationsOnceAndIsIdempotent() throws SQLException {
        SQLiteDataSource ds = dataSource();
        MigrationRunner runner = new MigrationRunner(ds, Clock.systemDefaultZone());
        runner.migrate();
        runner.migrate();
        assertThat(runner.currentVersion()).isGreaterThanOrEqualTo(1);

        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            var rs = st.executeQuery("SELECT COUNT(*) FROM schema_version");
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(runner.findMigrations().size());
        }
    }

    @Test
    void foreignKeysAndConstraintsAreEnforced() throws SQLException {
        SQLiteDataSource ds = dataSource();
        new MigrationRunner(ds, Clock.systemDefaultZone()).migrate();
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            assertThatThrownBy(() -> st.execute("INSERT INTO time_entry (user_id, project_id, work_date, duration_sec, source, created_at, updated_at) "
                    + "VALUES (999, 999, '2026-01-01', 60, 'MANUAL', 'x', 'x')"))
                    .hasMessageContaining("FOREIGN KEY");
            assertThatThrownBy(() -> st.execute("INSERT INTO user_role (user_id, role) VALUES (1, 'SUPERUSER')"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void splitsStatementsAndSkipsComments() {
        List<String> stmts = MigrationRunner.splitStatements("""
                -- comment
                CREATE TABLE a (
                    id INTEGER -- trailing comment stays, sqlite ignores it
                );

                CREATE INDEX x ON a (id);
                """);
        assertThat(stmts).hasSize(2);
        assertThat(stmts.get(0)).startsWith("CREATE TABLE a (").doesNotEndWith(";");
        assertThat(stmts.get(1)).isEqualTo("CREATE INDEX x ON a (id)");
    }

    @Test
    void failingMigrationIsRolledBack(@TempDir Path migrations) throws Exception {
        java.nio.file.Files.writeString(migrations.resolve("V1__ok.sql"), "CREATE TABLE t1 (id INTEGER);");
        java.nio.file.Files.writeString(migrations.resolve("V2__broken.sql"), "CREATE TABLE t2 (id INTEGER);\nTHIS IS NOT SQL;");
        SQLiteDataSource ds = dataSource();
        MigrationRunner runner = new MigrationRunner(ds, Clock.systemDefaultZone(), "file:" + migrations + "/*.sql");

        assertThatThrownBy(runner::migrate).isInstanceOf(DbException.class).hasMessageContaining("V2");
        assertThat(runner.currentVersion()).isEqualTo(1);
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            var rs = st.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE name = 't2'");
            rs.next();
            assertThat(rs.getInt(1)).isZero();
        }
    }
}
