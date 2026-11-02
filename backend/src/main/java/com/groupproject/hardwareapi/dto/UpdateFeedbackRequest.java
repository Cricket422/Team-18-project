package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;

/**
 * Body of PATCH /api/admin/feedback/{id}: change the status, the priority, or both. Fields left out don't change.
 * Example: {"status": "resolved"}.
 */
public record UpdateFeedbackRequest(
        @Pattern(regexp = "new|in_review|resolved|dismissed", message = "must be new, in_review, resolved or dismissed")
        String status,
        @Pattern(regexp = "low|normal|high", message = "must be low, normal or high") String priority) {

    @JsonIgnore
    @AssertTrue(message = "give status, priority or both")
    public boolean isAnythingToChange() {
        return status != null || priority != null;
    }
}
