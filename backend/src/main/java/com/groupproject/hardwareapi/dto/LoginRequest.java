package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /api/auth/login. */
public record LoginRequest(
        @NotBlank(message = "email is required") String email,
        @NotBlank(message = "password is required") String password) {

    /** Spaces around the email are dropped (easy to paste by accident). Passwords are kept exactly as typed. */
    public LoginRequest {
        email = email == null ? null : email.trim();
    }

    /** Hides the password if this object is ever logged. */
    @Override
    public String toString() {
        return "LoginRequest[email=" + email + "]";
    }
}
