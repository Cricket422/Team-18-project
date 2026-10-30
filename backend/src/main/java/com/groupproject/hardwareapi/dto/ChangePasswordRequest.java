package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /api/me/password. The current password is required, so a session left open can't be taken over. */
public record ChangePasswordRequest(
        @NotNull(message = "currentPassword is required") String currentPassword,

        @NotNull(message = "newPassword is required")
        @Size(min = 10, max = 72, message = "must be 10 to 72 characters") String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[hidden]";
    }
}
