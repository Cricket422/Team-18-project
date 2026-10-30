package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.AccountResponse;
import com.groupproject.hardwareapi.dto.ChangePasswordRequest;
import com.groupproject.hardwareapi.dto.CloseAccountRequest;
import com.groupproject.hardwareapi.dto.UpdateAccountRequest;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.SessionLogin;
import com.groupproject.hardwareapi.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in user's own account. Everything under /api/me needs a login (see SecurityConfig), and every
 * PATCH/POST/DELETE needs the CSRF token. Users can only ever reach their own account: the ID always comes from
 * the session, never from the request.
 */
@RestController
@RequestMapping("/api/me")
public class AccountController {

    private final AccountService accounts;
    private final SessionLogin sessionLogin;

    public AccountController(AccountService accounts, SessionLogin sessionLogin) {
        this.accounts = accounts;
        this.sessionLogin = sessionLogin;
    }

    /** Who am I? 200 with the account, or 401 if not logged in (or the account has since been closed). */
    @GetMapping
    public AccountResponse me(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest request,
                              HttpServletResponse response) {
        return AccountResponse.of(activeAccount(me, request, response));
    }

    /** Changes the display name. Example body: {"displayName": "Sam S"}. 200 with the updated account. */
    @PatchMapping
    public AccountResponse update(@AuthenticationPrincipal AccountPrincipal me, @Valid @RequestBody UpdateAccountRequest body,
                                  HttpServletRequest request, HttpServletResponse response) {
        UserAccount account = activeAccount(me, request, response);
        return AccountResponse.of(accounts.updateDisplayName(account.userId(), body.displayName()));
    }

    /**
     * Changes the password. Example body: {"currentPassword": "...", "newPassword": "..."}.
     * 204 on success; 400 if the current password is wrong or the new one breaks the rules.
     * The session gets a new ID and CSRF token afterwards, so fetch the token again.
     */
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AccountPrincipal me, @Valid @RequestBody ChangePasswordRequest body,
                               HttpServletRequest request, HttpServletResponse response) {
        UserAccount account = activeAccount(me, request, response);
        accounts.changePassword(account.userId(), body.currentPassword(), body.newPassword());
        AccountPrincipal refreshed = new AccountPrincipal(account);
        refreshed.eraseCredentials();
        sessionLogin.logIn(UsernamePasswordAuthenticationToken.authenticated(refreshed, null, refreshed.getAuthorities()),
                request, response);
    }

    /**
     * Closes the account and logs out. Example body: {"password": "..."}.
     * 204 on success; 400 if the password is wrong. The account can't log in again, but its row is kept so feedback
     * it sent stays intact.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@AuthenticationPrincipal AccountPrincipal me, @Valid @RequestBody CloseAccountRequest body,
                      HttpServletRequest request, HttpServletResponse response) {
        UserAccount account = activeAccount(me, request, response);
        accounts.closeAccount(account.userId(), body.password());
        sessionLogin.logOut(request, response);
    }

    /**
     * The logged-in account, checked against the database: if it was closed (e.g. from another browser) since this
     * session logged in, the session is ended and the request gets 401.
     */
    private UserAccount activeAccount(AccountPrincipal me, HttpServletRequest request, HttpServletResponse response) {
        if (me == null) {
            throw new InsufficientAuthenticationException("Not logged in");
        }
        return accounts.findActive(me.userId()).orElseThrow(() -> {
            sessionLogin.logOut(request, response);
            return new InsufficientAuthenticationException("Account no longer active");
        });
    }
}
