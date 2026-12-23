package org.timetracker.user;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.timetracker.common.NotFoundException;
import org.timetracker.common.ValidationException;
import org.timetracker.db.DuplicateKeyException;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class UserService {

    public static final int MIN_PASSWORD_LENGTH = 10;
    private static final Pattern USERNAME = Pattern.compile("^[a-zA-Z0-9._-]{2,50}$");
    private static final String PW_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    private final UserDao userDao;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public UserService(UserDao userDao, PasswordEncoder passwordEncoder, Clock clock) {
        this.userDao = userDao;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    public List<User> findAll() {
        return userDao.findAll();
    }

    public User get(long id) {
        return userDao.findById(id).orElseThrow(() -> new NotFoundException("User", id));
    }

    public User getByUsername(String username) {
        return userDao.findByUsername(username).orElseThrow(() -> new NotFoundException("User", username));
    }

    /**
     * Creates a user. If password is null a random one is generated and must be changed on first login.
     *
     * @return the plain password that was set (so the admin can hand it over)
     */
    @Transactional
    public String create(String username, String displayName, String email, Set<Role> roles, String password) {
        validateProfile(username, displayName, email, roles);
        boolean generated = password == null || password.isBlank();
        String plain = generated ? generatePassword() : password;
        if (!generated) {
            validatePassword(plain);
        }
        User u = new User();
        u.setUsername(username.trim());
        u.setDisplayName(displayName.trim());
        u.setEmail(blankToNull(email));
        u.setRoles(roles);
        u.setActive(true);
        // admin-chosen passwords are temporary too: the user has to pick their own
        u.setMustChangePassword(true);
        u.setPasswordHash(passwordEncoder.encode(plain));
        u.setCreatedAt(LocalDateTime.now(clock));
        try {
            userDao.insert(u);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Username '" + username + "' is already taken");
        }
        return plain;
    }

    @Transactional
    public void update(long id, String username, String displayName, String email, Set<Role> roles, boolean active) {
        validateProfile(username, displayName, email, roles);
        User u = get(id);
        boolean wasAdmin = u.isActive() && u.hasRole(Role.ADMIN);
        u.setUsername(username.trim());
        u.setDisplayName(displayName.trim());
        u.setEmail(blankToNull(email));
        u.setRoles(roles);
        u.setActive(active);
        boolean isAdmin = u.isActive() && u.hasRole(Role.ADMIN);
        if (wasAdmin && !isAdmin && userDao.countActiveAdmins() <= 1) {
            throw new ValidationException("Cannot remove the last active administrator");
        }
        try {
            userDao.update(u);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Username '" + username + "' is already taken");
        }
    }

    /** Admin reset. Returns the new temporary password. */
    @Transactional
    public String resetPassword(long id) {
        get(id);
        String plain = generatePassword();
        userDao.updatePassword(id, passwordEncoder.encode(plain), true);
        return plain;
    }

    @Transactional
    public void changeOwnPassword(long id, String currentPassword, String newPassword, String confirmation) {
        User u = get(id);
        if (!passwordEncoder.matches(currentPassword == null ? "" : currentPassword, u.getPasswordHash())) {
            throw new ValidationException("Current password is wrong");
        }
        if (newPassword == null || !newPassword.equals(confirmation)) {
            throw new ValidationException("New password and confirmation do not match");
        }
        if (passwordEncoder.matches(newPassword, u.getPasswordHash())) {
            throw new ValidationException("New password must differ from the current one");
        }
        validatePassword(newPassword);
        userDao.updatePassword(id, passwordEncoder.encode(newPassword), false);
    }

    public void recordLogin(long id) {
        userDao.updateLastLogin(id, LocalDateTime.now(clock));
    }

    void validatePassword(String pw) {
        if (pw.length() < MIN_PASSWORD_LENGTH) {
            throw new ValidationException("Password must have at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (pw.length() > 72) {
            // bcrypt ignores everything after 72 bytes
            throw new ValidationException("Password must not be longer than 72 characters");
        }
    }

    private void validateProfile(String username, String displayName, String email, Set<Role> roles) {
        List<String> errors = new ArrayList<>();
        if (username == null || !USERNAME.matcher(username.trim()).matches()) {
            errors.add("Username must be 2-50 characters: letters, digits, '.', '_' or '-'");
        }
        if (displayName == null || displayName.isBlank()) {
            errors.add("Display name is required");
        }
        if (email != null && !email.isBlank() && !email.contains("@")) {
            errors.add("E-mail address looks invalid");
        }
        if (roles == null || roles.isEmpty()) {
            errors.add("At least one role is required");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    String generatePassword() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 14; i++) {
            sb.append(PW_CHARS.charAt(random.nextInt(PW_CHARS.length())));
        }
        return sb.toString();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
