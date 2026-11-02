package com.groupproject.hardwareapi.security;

import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
}
