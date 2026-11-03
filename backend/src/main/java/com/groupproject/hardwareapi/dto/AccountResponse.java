package com.groupproject.hardwareapi.dto;

import com.groupproject.hardwareapi.model.UserAccount;

import java.time.OffsetDateTime;

/**
 * What the API says about an account: never the password hash.
 *
 * @param mustChangePassword true after an admin reset the password: send the user to "choose a new password"
 *                           (until then every other /api/me request gets 403)
 */
public record AccountResponse(long userId, String email, String displayName, String role,
                              OffsetDateTime createdAt, OffsetDateTime lastLoginAt, boolean mustChangePassword) {

    public static AccountResponse of(UserAccount a) {
        return new AccountResponse(a.userId(), a.email(), a.displayName(), a.role(), a.createdAt(), a.lastLoginAt(),
                a.mustChangePassword());
    }
}
