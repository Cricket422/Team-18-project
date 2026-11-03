package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Body of PUT /api/admin/users/{id}/role, e.g. {"role": "admin"}. */
public record RoleChangeRequest(
        @NotBlank(message = "role is required") @Pattern(regexp = "user|admin", message = "must be user or admin")
        String role) {
}
