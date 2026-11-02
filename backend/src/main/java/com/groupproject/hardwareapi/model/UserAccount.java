package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.user_account. Internal only: it holds the password hash, so it is never returned to the client
 * (see AccountResponse for what the API sends back).
 *
 * @param role               "user" or "admin"
 * @param active             false once the account is closed or suspended; the row is kept so feedback stays intact
 * @param mustChangePassword true after an admin resets the password: the user must choose a new one before doing
 *                           anything else
 * @param sessionsValidFrom  logins from before this time are ended (null = no cut-off)
 */
public record UserAccount(long userId, String email, String passwordHash, String displayName, String role,
                          boolean active, OffsetDateTime createdAt, OffsetDateTime lastLoginAt,
                          boolean mustChangePassword, OffsetDateTime sessionsValidFrom) {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ADMIN = "admin";

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }
}
