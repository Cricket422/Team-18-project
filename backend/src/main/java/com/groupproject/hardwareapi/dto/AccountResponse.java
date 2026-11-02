package com.groupproject.hardwareapi.dto;

import com.groupproject.hardwareapi.model.UserAccount;

import java.time.OffsetDateTime;

/** What the API says about an account: never the password hash. */
public record AccountResponse(long userId, String email, String displayName, String role,
                              OffsetDateTime createdAt, OffsetDateTime lastLoginAt) {

    public static AccountResponse of(UserAccount a) {
        return new AccountResponse(a.userId(), a.email(), a.displayName(), a.role(), a.createdAt(), a.lastLoginAt());
    }
}
