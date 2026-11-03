package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotNull;

/** Body of DELETE /api/me: the password, to confirm it's really the account holder. */
public record CloseAccountRequest(@NotNull(message = "password is required") String password) {

    @Override
    public String toString() {
        return "CloseAccountRequest[hidden]";
    }
}
