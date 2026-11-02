package com.groupproject.hardwareapi.security;

import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Component;

/**
 * The account behind the current request, checked against the database every time. If it has been closed since
 * this session logged in (e.g. from another browser), the session is ended and the request gets 401.
 * Used by every /api/me endpoint.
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
        return accounts.findActive(me.userId()).orElseThrow(() -> {
            sessionLogin.logOut(request, response);
            return new InsufficientAuthenticationException("Account no longer active");
        });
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
