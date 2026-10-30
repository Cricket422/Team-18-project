package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/auth/register.
 * Passwords: at least 10 characters (length matters far more than symbols), at most 72 bytes (BCrypt's limit).
 */
public record RegisterRequest(
        @NotBlank(message = "email is required")
        @Email(message = "must be a valid email address")
        @Size(max = 254, message = "must be at most 254 characters") String email,

        @NotNull(message = "password is required")
        @Size(min = 10, max = 72, message = "must be 10 to 72 characters") String password,

        @NotBlank(message = "displayName is required")
        @Size(max = 60, message = "must be at most 60 characters") String displayName) {

    /** Spaces around the email and name are dropped before validation (easy to paste by accident). */
    public RegisterRequest {
        email = email == null ? null : email.trim();
        displayName = displayName == null ? null : displayName.trim();
    }

    /** Hides the password if this object is ever logged. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", displayName=" + displayName + "]";
    }
}
