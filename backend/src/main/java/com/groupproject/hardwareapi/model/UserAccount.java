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
 * @param erasedAt           when the account was deleted (UK GDPR erasure), or null. A deleted account keeps its
 *                           row and ID, but its email, name and password have been replaced
 * @param selfDeactivated    true when the user deactivated the account themselves, so logging in with the right
 *                           password reactivates it; false for an active account, one an admin suspended, or a
 *                           deleted one
 */
public record UserAccount(long userId, String email, String passwordHash, String displayName, String role,
                          boolean active, OffsetDateTime createdAt, OffsetDateTime lastLoginAt,
                          boolean mustChangePassword, OffsetDateTime sessionsValidFrom, OffsetDateTime erasedAt,
                          boolean selfDeactivated) {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ADMIN = "admin";

    /** The display name a deleted account is left with. */
    public static final String ERASED_NAME = "Deleted user";

    /** Stored instead of a password hash once an account is deleted: no password can ever match it. */
    public static final String ERASED_PASSWORD_HASH = "!deleted";

    /** The email a deleted account is left with: unique, and ".invalid" can never be a real address. */
    public static String erasedEmail(long userId) {
        return "deleted-" + userId + "@deleted.invalid";
    }

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }

    public boolean isErased() {
        return erasedAt != null;
    }
}
