package com.groupproject.hardwareapi.dto;

import com.groupproject.hardwareapi.model.UserAccount;

import java.time.OffsetDateTime;

/**
 * An account as admins see it in the user list (never the password hash).
 *
 * @param active             false = closed by the user or suspended by an admin (the audit history says which)
 * @param mustChangePassword true while a temporary password from an admin hasn't been replaced
 */
public record AdminUserSummary(long userId, String email, String displayName, String role, boolean active,
                               boolean mustChangePassword, OffsetDateTime createdAt, OffsetDateTime lastLoginAt) {

    public static AdminUserSummary of(UserAccount a) {
        return new AdminUserSummary(a.userId(), a.email(), a.displayName(), a.role(), a.active(),
                a.mustChangePassword(), a.createdAt(), a.lastLoginAt());
    }
}
