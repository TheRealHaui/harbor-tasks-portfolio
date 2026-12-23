package org.timetracker.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal schema migration: applies classpath:db/migration/V{n}__name.sql in order
 * and records them in schema_version. Each file runs in its own transaction.
 * <p>
 * Limitation: statements are split on ';' at the end of a line, so no triggers with
 * BEGIN ... END blocks. Good enough for what we need.
 */
public class MigrationRunner {

    private static final Logger log = LoggerFactory.getLogger(MigrationRunner.class);
    private static final Pattern FILE_NAME = Pattern.compile("V(\\d+)__(.+)\\.sql");

    private final DataSource dataSource;
    private final Clock clock;
    private final String location;

    public MigrationRunner(DataSource dataSource, Clock clock) {
        this(dataSource, clock, "classpath:db/migration/*.sql");
    }

    public MigrationRunner(DataSource dataSource, Clock clock, String location) {
        this.dataSource = dataSource;
        this.clock = clock;
        this.location = location;
    }

    public void migrate() {
        List<Migration> migrations = findMigrations();
        try (Connection con = dataSource.getConnection()) {
            ensureVersionTable(con);
            int current = currentVersion(con);
            for (Migration m : migrations) {
                if (m.version <= current) {
                    continue;
                }
                log.info("Applying migration V{} ({})", m.version, m.description);
                apply(con, m);
            }
        } catch (SQLException e) {
            throw new DbException("Migration failed: " + e.getMessage(), e);
        }
    }

    public int currentVersion() {
        try (Connection con = dataSource.getConnection()) {
            ensureVersionTable(con);
            return currentVersion(con);
        } catch (SQLException e) {
            throw new DbException("Cannot read schema version", e);
        }
    }

    private void apply(Connection con, Migration m) throws SQLException {
        boolean oldAutoCommit = con.getAutoCommit();
        con.setAutoCommit(false);
        try (Statement st = con.createStatement()) {
            for (String sql : splitStatements(m.sql)) {
                st.execute(sql);
            }
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO schema_version (version, description, applied_at) VALUES (?, ?, ?)")) {
                ps.setInt(1, m.version);
                ps.setString(2, m.description);
                ps.setString(3, Dates.format(LocalDateTime.now(clock)));
                ps.executeUpdate();
            }
            con.commit();
        } catch (SQLException | RuntimeException e) {
            con.rollback();
            throw new DbException("Migration V" + m.version + " failed: " + e.getMessage(), e);
        } finally {
            con.setAutoCommit(oldAutoCommit);
        }
    }

    private void ensureVersionTable(Connection con) throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                    + "version INTEGER PRIMARY KEY, description TEXT NOT NULL, applied_at TEXT NOT NULL)");
        }
    }

    private int currentVersion(Connection con) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    List<Migration> findMigrations() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(location);
            List<Migration> result = new ArrayList<>();
            for (Resource r : resources) {
                String name = r.getFilename();
                if (name == null) continue;
                Matcher matcher = FILE_NAME.matcher(name);
                if (!matcher.matches()) {
                    log.warn("Ignoring migration file with unexpected name: {}", name);
                    continue;
                }
                String sql = new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                result.add(new Migration(Integer.parseInt(matcher.group(1)), matcher.group(2).replace('_', ' '), sql));
            }
            result.sort(Comparator.comparingInt(m -> m.version));
            for (int i = 1; i < result.size(); i++) {
                if (result.get(i).version == result.get(i - 1).version) {
                    throw new IllegalStateException("Duplicate migration version " + result.get(i).version);
                }
            }
            return result;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read migrations from " + location, e);
        }
    }

    static List<String> splitStatements(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : script.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                continue;
            }
            current.append(line).append('\n');
            if (trimmed.endsWith(";")) {
                String stmt = current.toString().trim();
                statements.add(stmt.substring(0, stmt.length() - 1));
                current.setLength(0);
            }
        }
        if (!current.toString().isBlank()) {
            statements.add(current.toString().trim());
        }
        return statements;
    }

    record Migration(int version, String description, String sql) {
    }
}
