package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /api/me. Only the display name can be changed (changing the email would need it re-verified). */
public record UpdateAccountRequest(
        @NotBlank(message = "displayName is required")
        @Size(max = 60, message = "must be at most 60 characters") String displayName) {

    public UpdateAccountRequest {
        displayName = displayName == null ? null : displayName.trim();
    }
}
