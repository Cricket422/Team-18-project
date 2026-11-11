package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.config.SecurityConfig;
import com.groupproject.hardwareapi.dto.AccountResponse;
import com.groupproject.hardwareapi.dto.LoginRequest;
import com.groupproject.hardwareapi.dto.RegisterRequest;
import com.groupproject.hardwareapi.exception.LoginFailedException;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.SessionLogin;
import com.groupproject.hardwareapi.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Map;

/**
 * Registering and logging in. Every POST here needs the CSRF token (header X-XSRF-TOKEN, from GET /api/auth/csrf).
 * Log out is POST /api/auth/logout, handled by SecurityConfig.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AccountService accounts;
    private final AuthenticationManager authenticationManager;
    private final SessionLogin sessionLogin;

    public AuthController(AccountService accounts, AuthenticationManager authenticationManager, SessionLogin sessionLogin) {
        this.accounts = accounts;
        this.authenticationManager = authenticationManager;
        this.sessionLogin = sessionLogin;
    }

    /**
     * A CSRF token for requests that change data (POST/PATCH/DELETE on /api/auth and /api/me).
     * Send it back in the {@code X-XSRF-TOKEN} header. Call this when the page loads, and again after
     * logging in or out (the token changes then).
     * Example response: {"headerName": "X-XSRF-TOKEN", "token": "4f1c..."}
     */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", SecurityConfig.CSRF_HEADER, "token", token.getToken());
    }

    /**
     * Creates an account and logs straight in. 201 with the account; 400 if a field is invalid;
     * 409 if the email is already registered.
     * Example body: {"email": "sam@example.com", "password": "at least 10 chars", "displayName": "Sam"}
     */
    @PostMapping("/register")
    public ResponseEntity<AccountResponse> register(@Valid @RequestBody RegisterRequest body,
                                                    HttpServletRequest request, HttpServletResponse response) {
        UserAccount created = accounts.register(body);
        AccountPrincipal principal = new AccountPrincipal(created);
        principal.eraseCredentials();
        sessionLogin.logIn(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()),
                request, response);
        UserAccount account = accounts.recordLogin(created.userId());
        return ResponseEntity.created(URI.create("/api/me")).body(AccountResponse.of(account));
    }

    /**
     * Logs in. 200 with the account; 401 "Email or password is incorrect" for a wrong password, an unknown email
     * or a suspended or deleted account alike, so the response doesn't reveal who has an account.
     * An account the user deactivated themselves is reactivated by logging in with the right password: the answer
     * then has "reactivated": true.
     * Example body: {"email": "sam@example.com", "password": "..."}
     */
    @PostMapping("/login")
    public AccountResponse login(@Valid @RequestBody LoginRequest body,
                                 HttpServletRequest request, HttpServletResponse response) {
        boolean reactivated = accounts.reactivateOnLogin(body.email(), body.password());
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(body.email().trim(), body.password()));
        } catch (AuthenticationException e) {
            throw new LoginFailedException();
        }
        sessionLogin.logIn(authentication, request, response);
        long userId = ((AccountPrincipal) authentication.getPrincipal()).userId();
        return AccountResponse.of(accounts.recordLogin(userId), reactivated);
    }
}
