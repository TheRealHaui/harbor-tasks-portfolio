package org.timetracker.support;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.timetracker.catalog.CatalogService;
import org.timetracker.security.AppUserPrincipal;
import org.timetracker.time.EntrySource;
import org.timetracker.time.TimeEntryDao;
import org.timetracker.user.Role;
import org.timetracker.user.User;
import org.timetracker.user.UserDao;
import org.timetracker.user.UserService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;

/** Small helpers to create test data through the real services/DAOs. */
public class TestData {

    public static final String PASSWORD = "test-password-123";

    @Autowired
    private UserService userService;
    @Autowired
    private UserDao userDao;
    @Autowired
    private CatalogService catalogService;
    @Autowired
    private TimeEntryDao timeEntryDao;
    @Autowired
    private PasswordEncoder passwordEncoder;

    /** User with a known password that does not need to be changed. */
    public long user(String username, Role... roles) {
        userService.create(username, capitalize(username), null, EnumSet.of(roles[0], roles), PASSWORD);
        long id = userDao.findByUsername(username).orElseThrow().getId();
        userDao.updatePassword(id, passwordEncoder.encode(PASSWORD), false);
        return id;
    }

    public AppUserPrincipal principal(String username) {
        User u = userDao.findByUsername(username).orElseThrow();
        return new AppUserPrincipal(u);
    }

    public long client(String name) {
        return catalogService.createClient(name);
    }

    public long project(long clientId, String name, boolean billable) {
        return catalogService.createProject(clientId, name, null, billable);
    }

    public long task(long projectId, String name) {
        return catalogService.createTask(projectId, name);
    }

    /** Inserts a finished entry directly (no validation), duration in minutes. */
    public long entry(long userId, long projectId, Long taskId, LocalDate date, LocalTime start, int minutes,
                      boolean billable, String description) {
        LocalDateTime s = start == null ? null : date.atTime(start);
        LocalDateTime e = start == null ? null : s.plusMinutes(minutes);
        return timeEntryDao.insert(userId, projectId, taskId, date, s, e, minutes * 60L, description, billable,
                EntrySource.MANUAL, null, LocalDateTime.of(2026, 1, 1, 0, 0));
    }

    private static String capitalize(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
