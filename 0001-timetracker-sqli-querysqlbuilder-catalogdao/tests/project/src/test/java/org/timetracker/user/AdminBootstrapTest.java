package org.timetracker.user;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.timetracker.config.AppProperties;
import org.timetracker.support.IntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class AdminBootstrapTest extends IntegrationTest {

    private static final String WARNING = "DEFAULT password";

    @Autowired
    UserDao userDao;
    @Autowired
    UserService users;
    @Autowired
    PasswordEncoder encoder;
    @Autowired
    AdminBootstrap contextBootstrap;

    @BeforeEach
    void removeAdmin() {
        db.update("DELETE FROM user_role");
        db.update("DELETE FROM app_user");
    }

    /** The database is shared with the other integration tests, which expect the original admin. */
    @AfterEach
    void restoreAdmin() {
        removeAdmin();
        contextBootstrap.run(null);
    }

    @Test
    void usesAndLogsDefaultPasswordWhenNoneIsConfigured(CapturedOutput output) {
        start("");

        User admin = users.getByUsername("admin");
        assertThat(encoder.matches(AdminBootstrap.DEFAULT_PASSWORD, admin.getPasswordHash())).isTrue();
        assertThat(admin.isMustChangePassword()).isTrue();
        assertThat(output).contains(WARNING, AdminBootstrap.DEFAULT_PASSWORD);
    }

    @Test
    void configuredPasswordIsUsedAndNeverLogged(CapturedOutput output) {
        start("my-own-password");

        assertThat(encoder.matches("my-own-password", users.getByUsername("admin").getPasswordHash())).isTrue();
        assertThat(output).doesNotContain(WARNING).doesNotContain("my-own-password");
    }

    @Test
    void warnsOnEveryStartUntilPasswordIsChanged(CapturedOutput output) {
        start("");
        start("");
        assertThat(output.getAll().split(WARNING, -1)).hasSize(3); // two warnings

        users.changeOwnPassword(users.getByUsername("admin").getId(),
                AdminBootstrap.DEFAULT_PASSWORD, "new-password-1", "new-password-1");
        start("");
        assertThat(output.getAll().split(WARNING, -1)).hasSize(3); // no third one
    }

    private void start(String configuredPassword) {
        AppProperties props = new AppProperties();
        props.getBootstrap().setAdminPassword(configuredPassword);
        new AdminBootstrap(userDao, users, encoder, props).run(null);
    }
}
