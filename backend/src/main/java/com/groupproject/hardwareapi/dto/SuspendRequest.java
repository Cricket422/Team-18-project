package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.Size;

/** Optional body of POST /api/admin/users/{id}/suspend, e.g. {"reason": "Spamming feedback"}. Goes in the audit log. */
public record SuspendRequest(@Size(max = 500, message = "must be at most 500 characters") String reason) {

    public SuspendRequest {
        reason = reason == null || reason.isBlank() ? null : reason.trim();
    }
}
