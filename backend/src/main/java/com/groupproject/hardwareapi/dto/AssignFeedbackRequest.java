package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Body of PUT /api/admin/feedback/{id}/assignee, e.g. {"adminId": 1}. The account must be an active admin. */
public record AssignFeedbackRequest(
        @NotNull(message = "adminId is required") @Positive(message = "must be more than 0") Long adminId) {
}
