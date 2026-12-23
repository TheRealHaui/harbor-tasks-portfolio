package org.timetracker.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.timetracker.config.AppProperties;

import java.util.EnumSet;

/**
 * Creates the initial "admin" account when the database has no active admin, and warns on every
 * start for as long as that account still has the well-known default password.
 */
@Component
@Order(1)
public class AdminBootstrap implements ApplicationRunner {

    /**
     * Used when app.bootstrap.admin-password is empty. A fixed default makes the first login easy, but it is
     * public knowledge. That is only acceptable because UserService.create() forces a password change at the
     * first login. Must satisfy UserService.MIN_PASSWORD_LENGTH, otherwise the first start fails.
     */
    public static final String DEFAULT_PASSWORD = "change-me-please";

    private static final String ADMIN = "admin";
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserDao userDao;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties props;

    public AdminBootstrap(UserDao userDao, UserService userService, PasswordEncoder passwordEncoder, AppProperties props) {
        this.userDao = userDao;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userDao.countActiveAdmins() == 0) {
            createAdmin();
        }
        // Checked on every start, not only at creation: until the first login, anyone who
        // can reach the server can take over the account.
        if (defaultPasswordActive()) {
            // Logging this password is fine, it is public anyway. Configured passwords are never logged.
            log.warn("""

                    ==========================================================
                     The administrator still has the DEFAULT password
                       username: {}
                       password: {}
                     Log in and change it now. Until then, anyone who can
                     reach this server can log in as administrator.
                    ==========================================================""", ADMIN, DEFAULT_PASSWORD);
        }
    }

    private void createAdmin() {
        if (userDao.findByUsername(ADMIN).isPresent()) {
            log.warn("No active administrator exists, but user 'admin' is present (inactive or without ADMIN role). "
                    + "Fix this directly in the database, see docs/operations.md.");
            return;
        }
        String configured = props.getBootstrap().getAdminPassword();
        boolean useDefault = configured == null || configured.isBlank();
        userService.create(ADMIN, "Administrator", null, EnumSet.of(Role.ADMIN, Role.USER),
                useDefault ? DEFAULT_PASSWORD : configured);
        log.info("Created initial administrator 'admin' with the {} password", useDefault ? "default" : "configured");
    }

    private boolean defaultPasswordActive() {
        return userDao.findByUsername(ADMIN)
                .filter(User::isActive)
                // cheap check first: BCrypt is slow on purpose and would otherwise delay every start
                .filter(User::isMustChangePassword)
                .filter(u -> passwordEncoder.matches(DEFAULT_PASSWORD, u.getPasswordHash()))
                .isPresent();
    }
}
