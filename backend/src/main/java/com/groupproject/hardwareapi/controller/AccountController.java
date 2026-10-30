package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.AccountResponse;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The logged-in user's own account. Everything under /api/me needs a login (see SecurityConfig). */
@RestController
@RequestMapping("/api/me")
public class AccountController {

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    /** Who am I? 200 with the account, or 401 if not logged in (or the account has since been closed). */
    @GetMapping
    public AccountResponse me(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest request) {
        if (me == null) {
            throw new InsufficientAuthenticationException("Not logged in");
        }
        return accounts.findActive(me.userId())
                .map(AccountResponse::of)
                .orElseThrow(() -> {
                    // closed or deleted since logging in: end the session
                    HttpSession session = request.getSession(false);
                    if (session != null) {
                        session.invalidate();
                    }
                    return new InsufficientAuthenticationException("Account no longer active");
                });
    }
}
