package com.groupproject.hardwareapi.security;

import com.groupproject.hardwareapi.model.UserAccount;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * The logged-in user, as Spring Security keeps it in the session. Controllers receive it with
 * {@code @AuthenticationPrincipal AccountPrincipal me}. The password hash is wiped straight after login
 * (eraseCredentials), so it never sits in the session.
 */
public class AccountPrincipal implements UserDetails, CredentialsContainer {

    private final long userId;
    private final String email;
    private final String displayName;
    private final String role;
    private final boolean active;
    private String passwordHash;
    /** When this login happened: an admin action on the account after this time ends it (see CurrentUser). */
    private final Instant loggedInAt = Instant.now();

    public AccountPrincipal(UserAccount account) {
        this.userId = account.userId();
        this.email = account.email();
        this.displayName = account.displayName();
        this.role = account.role();
        this.active = account.active();
        this.passwordHash = account.passwordHash();
    }

    public long userId() {
        return userId;
    }

    public String displayName() {
        return displayName;
    }

    public String role() {
        return role;
    }

    public Instant loggedInAt() {
        return loggedInAt;
    }

    /** "user" -> ROLE_USER, "admin" -> ROLE_ADMIN (what hasRole("ADMIN") checks). */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    /** Closed accounts can't log in. */
    @Override
    public boolean isEnabled() {
        return active;
    }

    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }
}
