package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/**
 * Body of PATCH /api/admin/users/{id}: correct the display name, the email, or both. Fields left out don't change.
 * Example: {"email": "sam.smith@example.com"}.
 */
public record AdminEditUserRequest(
        @Size(min = 1, max = 60, message = "must be 1 to 60 characters") String displayName,
        @Email(message = "must be a valid email address") @Size(max = 254, message = "must be at most 254 characters")
        String email) {

    public AdminEditUserRequest {
        displayName = displayName == null ? null : displayName.trim();
        email = email == null || email.isBlank() ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @JsonIgnore
    @AssertTrue(message = "give displayName, email or both")
    public boolean isAnythingToChange() {
        return displayName != null || email != null;
    }
}
