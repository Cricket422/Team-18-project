package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.user_account. Internal only: it holds the password hash, so it is never returned to the client
 * (see AccountResponse for what the API sends back).
 *
 * @param role   "user" or "admin"
 * @param active false once the account is closed; the row is kept so feedback history stays intact
 */
public record UserAccount(long userId, String email, String passwordHash, String displayName, String role,
                          boolean active, OffsetDateTime createdAt, OffsetDateTime lastLoginAt) {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ADMIN = "admin";
}
