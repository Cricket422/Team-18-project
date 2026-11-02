package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/admin/feedback/{id}/comments.
 * Example: {"body": "Thanks, we've corrected the battery figure.", "internal": false}.
 *
 * @param internal true = a note only admins see; false or left out = a reply the sender sees
 */
public record AdminCommentRequest(
        @NotBlank(message = "body is required") @Size(max = 5000, message = "must be at most 5000 characters")
        String body,
        Boolean internal) {

    public AdminCommentRequest {
        body = body == null || body.isBlank() ? null : body.strip();
    }

    public boolean isInternal() {
        return Boolean.TRUE.equals(internal);
    }
}
