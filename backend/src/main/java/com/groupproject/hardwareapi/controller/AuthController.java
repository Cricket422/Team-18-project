package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.config.SecurityConfig;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Logging in and out. Register and log in arrive in the next step; log out is handled by SecurityConfig. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /**
     * A CSRF token for requests that change data (POST/PATCH/DELETE on /api/auth and /api/me).
     * Send it back in the {@code X-XSRF-TOKEN} header. Call this once when the page loads, and again after
     * logging in or out.
     * Example response: {"headerName": "X-XSRF-TOKEN", "token": "4f1c..."}
     */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", SecurityConfig.CSRF_HEADER, "token", token.getToken());
    }
}
