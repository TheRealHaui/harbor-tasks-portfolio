package org.timetracker.db;

import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Component;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Thin helper around plain JDBC. Connections are obtained through
 * {@link DataSourceUtils} so that DAO calls take part in Spring-managed
 * transactions (@Transactional) when one is active.
 * <p>
 * Deliberately small: statements, parameters and mapping stay visible in the DAOs.
 */
@Component
public class Db {

    private final DataSource dataSource;

    public Db(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        Connection con = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(mapper.map(rs));
                }
                return result;
            }
        } catch (SQLException e) {
            throw translate(sql, e);
        } finally {
            DataSourceUtils.releaseConnection(con, dataSource);
        }
    }

    public <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> list = query(sql, mapper, params);
        if (list.size() > 1) {
            throw new DbException("Expected at most one row but got " + list.size() + ": " + sql, null);
        }
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public long queryLong(String sql, Object... params) {
        return queryOne(sql, rs -> rs.getLong(1), params).orElse(0L);
    }

    /** INSERT ... RETURNING id. Returns the generated id. */
    public long insert(String sql, Object... params) {
        if (!sql.toLowerCase().contains("returning")) {
            sql = sql + " RETURNING id";
        }
        final String finalSql = sql;
        return queryOne(finalSql, rs -> rs.getLong(1), params)
                .orElseThrow(() -> new DbException("Insert returned no id: " + finalSql, null));
    }

    public int update(String sql, Object... params) {
        Connection con = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw translate(sql, e);
        } finally {
            DataSourceUtils.releaseConnection(con, dataSource);
        }
    }

    /** Builds "?, ?, ?" for IN clauses. */
    public static String placeholders(Collection<?> values) {
        return String.join(", ", java.util.Collections.nCopies(values.size(), "?"));
    }

    static void bind(PreparedStatement ps, Object... params) throws SQLException {
        if (params == null) {
            return;
        }
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            int idx = i + 1;
            if (p == null) {
                ps.setNull(idx, Types.NULL);
            } else if (p instanceof Boolean b) {
                ps.setInt(idx, b ? 1 : 0);
            } else if (p instanceof LocalDate d) {
                ps.setString(idx, d.toString());
            } else if (p instanceof LocalDateTime t) {
                ps.setString(idx, Dates.format(t));
            } else if (p instanceof Enum<?> e) {
                ps.setString(idx, e.name());
            } else {
                ps.setObject(idx, p);
            }
        }
    }

    static DbException translate(String sql, SQLException e) {
        if (e instanceof SQLiteException se) {
            SQLiteErrorCode code = se.getResultCode();
            if (code == SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE || code == SQLiteErrorCode.SQLITE_CONSTRAINT_PRIMARYKEY) {
                return new DuplicateKeyException(e.getMessage(), e);
            }
        }
        return new DbException("SQL failed: " + e.getMessage() + " [" + sql + "]", e);
    }

    // ---- small ResultSet helpers, SQLite returns NULL integers as 0 otherwise ----

    public static Long getLongOrNull(ResultSet rs, String col) throws SQLException {
        long v = rs.getLong(col);
        return rs.wasNull() ? null : v;
    }

    public static boolean getBool(ResultSet rs, String col) throws SQLException {
        return rs.getInt(col) != 0;
    }

    public static LocalDate getDate(ResultSet rs, String col) throws SQLException {
        String s = rs.getString(col);
        return s == null ? null : LocalDate.parse(s);
    }

    public static LocalDateTime getDateTime(ResultSet rs, String col) throws SQLException {
        return Dates.parse(rs.getString(col));
    }
}
