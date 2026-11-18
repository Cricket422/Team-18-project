package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Body of DELETE /api/me: the password, to confirm it's really the account holder, and whether to delete the account
 * permanently ({@code "permanent": true}) or only deactivate it (left out or false).
 */
public record CloseAccountRequest(@NotNull(message = "password is required") String password, Boolean permanent) {

    /** True only for {@code "permanent": true}. */
    public boolean permanently() {
        return Boolean.TRUE.equals(permanent);
    }

    @Override
    public String toString() {
        return "CloseAccountRequest[hidden]";
    }
}
