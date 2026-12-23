package org.timetracker.user;

import org.springframework.stereotype.Repository;
import org.timetracker.db.Db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Repository
public class UserDao {

    private static final String COLUMNS =
            "id, username, display_name, email, password_hash, active, must_change_password, created_at, last_login_at";

    private final Db db;

    public UserDao(Db db) {
        this.db = db;
    }

    public Optional<User> findById(long id) {
        Optional<User> user = db.queryOne("SELECT " + COLUMNS + " FROM app_user WHERE id = ?", UserDao::map, id);
        user.ifPresent(this::loadRoles);
        return user;
    }

    public Optional<User> findByUsername(String username) {
        Optional<User> user = db.queryOne("SELECT " + COLUMNS + " FROM app_user WHERE username = ?", UserDao::map, username);
        user.ifPresent(this::loadRoles);
        return user;
    }

    public List<User> findAll() {
        List<User> users = db.query("SELECT " + COLUMNS + " FROM app_user ORDER BY active DESC, display_name", UserDao::map);
        // one query for all roles instead of N+1
        Map<Long, Set<Role>> roles = new HashMap<>();
        db.query("SELECT user_id, role FROM user_role", rs -> {
            roles.computeIfAbsent(rs.getLong("user_id"), k -> EnumSet.noneOf(Role.class)).add(Role.valueOf(rs.getString("role")));
            return null;
        });
        for (User u : users) {
            u.setRoles(roles.getOrDefault(u.getId(), EnumSet.noneOf(Role.class)));
        }
        return users;
    }

    public long insert(User u) {
        long id = db.insert("INSERT INTO app_user (username, display_name, email, password_hash, active, must_change_password, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                u.getUsername(), u.getDisplayName(), u.getEmail(), u.getPasswordHash(), u.isActive(), u.isMustChangePassword(),
                u.getCreatedAt());
        u.setId(id);
        saveRoles(id, u.getRoles());
        return id;
    }

    /** Updates profile fields and roles. Password is changed separately. */
    public void update(User u) {
        db.update("UPDATE app_user SET username = ?, display_name = ?, email = ?, active = ? WHERE id = ?",
                u.getUsername(), u.getDisplayName(), u.getEmail(), u.isActive(), u.getId());
        saveRoles(u.getId(), u.getRoles());
    }

    public void updatePassword(long userId, String hash, boolean mustChange) {
        db.update("UPDATE app_user SET password_hash = ?, must_change_password = ? WHERE id = ?", hash, mustChange, userId);
    }

    public void updateLastLogin(long userId, LocalDateTime when) {
        db.update("UPDATE app_user SET last_login_at = ? WHERE id = ?", when, userId);
    }

    public long countActiveAdmins() {
        return db.queryLong("SELECT COUNT(*) FROM app_user u JOIN user_role r ON r.user_id = u.id "
                + "WHERE u.active = 1 AND r.role = 'ADMIN'");
    }

    public long count() {
        return db.queryLong("SELECT COUNT(*) FROM app_user");
    }

    private void saveRoles(long userId, Set<Role> roles) {
        db.update("DELETE FROM user_role WHERE user_id = ?", userId);
        for (Role r : roles) {
            db.update("INSERT INTO user_role (user_id, role) VALUES (?, ?)", userId, r);
        }
    }

    private void loadRoles(User u) {
        List<Role> roles = db.query("SELECT role FROM user_role WHERE user_id = ?", rs -> Role.valueOf(rs.getString(1)), u.getId());
        u.setRoles(roles.isEmpty() ? EnumSet.noneOf(Role.class) : EnumSet.copyOf(roles));
    }

    static User map(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setUsername(rs.getString("username"));
        u.setDisplayName(rs.getString("display_name"));
        u.setEmail(rs.getString("email"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setActive(Db.getBool(rs, "active"));
        u.setMustChangePassword(Db.getBool(rs, "must_change_password"));
        u.setCreatedAt(Db.getDateTime(rs, "created_at"));
        u.setLastLoginAt(Db.getDateTime(rs, "last_login_at"));
        return u;
    }
}
