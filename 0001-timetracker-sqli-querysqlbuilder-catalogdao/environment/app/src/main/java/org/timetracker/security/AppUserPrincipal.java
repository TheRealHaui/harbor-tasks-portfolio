package org.timetracker.security;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.timetracker.user.Role;
import org.timetracker.user.User;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** What we keep in the session about the logged-in user. */
public class AppUserPrincipal implements UserDetails, CredentialsContainer, Serializable {

    private final long id;
    private final String username;
    private final String displayName;
    private String passwordHash;
    private final boolean active;
    private final boolean mustChangePassword;
    private final Set<Role> roles;

    public AppUserPrincipal(User u) {
        this.id = u.getId();
        this.username = u.getUsername();
        this.displayName = u.getDisplayName();
        this.passwordHash = u.getPasswordHash();
        this.active = u.isActive();
        this.mustChangePassword = u.isMustChangePassword();
        this.roles = Set.copyOf(u.getRoles());
    }

    public long getId() { return id; }
    public String getDisplayName() { return displayName; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public Set<Role> getRoles() { return roles; }

    public boolean isAdmin() {
        return roles.contains(Role.ADMIN);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<SimpleGrantedAuthority> list = roles.stream().map(r -> new SimpleGrantedAuthority(r.authority())).toList();
        return list;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    /** Called by Spring Security after authentication, so the hash does not end up in the session. */
    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
