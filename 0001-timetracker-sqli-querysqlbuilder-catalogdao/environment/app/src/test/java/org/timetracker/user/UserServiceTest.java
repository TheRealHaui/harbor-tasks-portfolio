package org.timetracker.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.timetracker.common.ValidationException;
import org.timetracker.support.IntegrationTest;
import org.timetracker.support.TestData;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserServiceTest extends IntegrationTest {

    @Autowired
    UserService users;
    @Autowired
    PasswordEncoder encoder;

    @Test
    void bootstrapAdminExists() {
        User admin = users.getByUsername("admin");
        assertThat(admin.getRoles()).contains(Role.ADMIN);
        assertThat(admin.isActive()).isTrue();
    }

    @Test
    void createWithGeneratedPassword() {
        String pw = users.create("jdoe", "Jane Doe", "jane@example.com", EnumSet.of(Role.USER, Role.EXPORTER), null);
        User u = users.getByUsername("JDOE"); // usernames are case-insensitive
        assertThat(pw).hasSizeGreaterThanOrEqualTo(UserService.MIN_PASSWORD_LENGTH);
        assertThat(encoder.matches(pw, u.getPasswordHash())).isTrue();
        assertThat(u.isMustChangePassword()).isTrue();
        assertThat(u.getRoles()).containsExactlyInAnyOrder(Role.USER, Role.EXPORTER);
        assertThat(u.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void validation() {
        assertThatThrownBy(() -> users.create("x", "X", null, EnumSet.of(Role.USER), null)).hasMessageContaining("Username");
        assertThatThrownBy(() -> users.create("has space", "X", null, EnumSet.of(Role.USER), null)).hasMessageContaining("Username");
        assertThatThrownBy(() -> users.create("ok", " ", null, EnumSet.of(Role.USER), null)).hasMessageContaining("Display name");
        assertThatThrownBy(() -> users.create("ok", "Ok", "no-at-sign", EnumSet.of(Role.USER), null)).hasMessageContaining("E-mail");
        assertThatThrownBy(() -> users.create("ok", "Ok", null, EnumSet.noneOf(Role.class), null)).hasMessageContaining("role");
        assertThatThrownBy(() -> users.create("ok", "Ok", null, EnumSet.of(Role.USER), "short")).hasMessageContaining("at least");
    }

    @Test
    void duplicateUsername() {
        data.user("alice", Role.USER);
        assertThatThrownBy(() -> users.create("Alice", "Other", null, EnumSet.of(Role.USER), null))
                .isInstanceOf(ValidationException.class).hasMessageContaining("already taken");
    }

    @Test
    void lastAdminCannotBeRemoved() {
        User admin = users.getByUsername("admin");
        assertThatThrownBy(() -> users.update(admin.getId(), "admin", "Administrator", null, EnumSet.of(Role.USER), true))
                .hasMessageContaining("last active administrator");
        assertThatThrownBy(() -> users.update(admin.getId(), "admin", "Administrator", null, EnumSet.of(Role.ADMIN), false))
                .hasMessageContaining("last active administrator");

        data.user("second", Role.ADMIN);
        users.update(admin.getId(), "admin", "Administrator", null, EnumSet.of(Role.ADMIN, Role.USER), false);
        assertThat(users.getByUsername("admin").isActive()).isFalse();
        // restore for other tests
        users.update(admin.getId(), "admin", "Administrator", null, EnumSet.of(Role.ADMIN, Role.USER), true);
    }

    @Test
    void changeOwnPassword() {
        long id = data.user("alice", Role.USER);
        assertThatThrownBy(() -> users.changeOwnPassword(id, "wrong", "new-password-1", "new-password-1"))
                .hasMessageContaining("Current password is wrong");
        assertThatThrownBy(() -> users.changeOwnPassword(id, TestData.PASSWORD, "new-password-1", "new-password-2"))
                .hasMessageContaining("do not match");
        assertThatThrownBy(() -> users.changeOwnPassword(id, TestData.PASSWORD, TestData.PASSWORD, TestData.PASSWORD))
                .hasMessageContaining("must differ");
        assertThatThrownBy(() -> users.changeOwnPassword(id, TestData.PASSWORD, "short", "short"))
                .hasMessageContaining("at least");

        users.changeOwnPassword(id, TestData.PASSWORD, "new-password-1", "new-password-1");
        assertThat(encoder.matches("new-password-1", users.get(id).getPasswordHash())).isTrue();
    }

    @Test
    void resetPasswordForcesChange() {
        long id = data.user("alice", Role.USER);
        String pw = users.resetPassword(id);
        User u = users.get(id);
        assertThat(encoder.matches(pw, u.getPasswordHash())).isTrue();
        assertThat(u.isMustChangePassword()).isTrue();
    }
}
