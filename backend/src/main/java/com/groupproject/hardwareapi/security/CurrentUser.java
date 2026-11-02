package com.groupproject.hardwareapi.security;

import com.groupproject.hardwareapi.exception.PasswordChangeRequiredException;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Component;

/**
 * The account behind the current request, checked against the database every time. The session is ended (401) if
 * the account has been closed or suspended since this login, or an admin has since reset its password or changed its
 * role or email. With a temporary password, everything except changing it gets 403.
 * Used by every /api/me and /api/admin endpoint.
 */
@Component
public class CurrentUser {

    private final AccountService accounts;
    private final SessionLogin sessionLogin;

    public CurrentUser(AccountService accounts, SessionLogin sessionLogin) {
        this.accounts = accounts;
        this.sessionLogin = sessionLogin;
    }

    public UserAccount require(AccountPrincipal me, HttpServletRequest request, HttpServletResponse response) {
        if (me == null) {
            throw new InsufficientAuthenticationException("Not logged in");
        }
        UserAccount account = accounts.findActive(me.userId())
                .filter(a -> a.sessionsValidFrom() == null || !me.loggedInAt().isBefore(a.sessionsValidFrom().toInstant()))
                .orElseThrow(() -> {
                    sessionLogin.logOut(request, response);
                    return new InsufficientAuthenticationException("Account closed, or this login was ended");
                });
        if (account.mustChangePassword() && !isPasswordChange(request)) {
            throw new PasswordChangeRequiredException();
        }
        return account;
    }

    /** With a temporary password, only "who am I?" and changing the password are allowed. */
    private static boolean isPasswordChange(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return ("GET".equals(request.getMethod()) && path.equals("/api/me"))
                || ("POST".equals(request.getMethod()) && path.equals("/api/me/password"));
    }

    /**
     * Like {@link #require}, and the account must be an admin right now. The role is read from the database on every
     * request, so an admin who is demoted loses access at once, not just at their next login.
     *
     * @throws AccessDeniedException (403) if the account is no longer an admin
     */
    public UserAccount requireAdmin(AccountPrincipal me, HttpServletRequest request, HttpServletResponse response) {
        UserAccount account = require(me, request, response);
        if (!UserAccount.ROLE_ADMIN.equals(account.role())) {
            throw new AccessDeniedException("Not an admin");
        }
        return account;
    }
}
