package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of PATCH /api/admin/feedback/{id}/comments/{commentId}: the comment's new text, e.g. with personal details
 * blanked out after the sender deleted their account. Example: {"body": "Thanks [name removed], we've fixed it."}.
 */
public record EditCommentRequest(
        @NotBlank(message = "body is required") @Size(max = 5000, message = "must be at most 5000 characters")
        String body) {

    public EditCommentRequest {
        body = body == null || body.isBlank() ? null : body.strip();
    }
}
