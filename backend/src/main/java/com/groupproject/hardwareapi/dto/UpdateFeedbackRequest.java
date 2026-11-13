package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PATCH /api/admin/feedback/{id}. Fields left out don't change. Examples: {"status": "resolved"};
 * after checking a deleted account's report for personal details:
 * {"message": "The battery life shown for my laptop is wrong.", "privacyChecked": true}.
 *
 * @param subject        new subject, e.g. with a name blanked out (3 to 200 characters)
 * @param message        new message (1 to 5000 characters)
 * @param privacyChecked true = an admin has checked the text for personal details (clears privacyCheckNeeded);
 *                       false = it needs checking again
 */
public record UpdateFeedbackRequest(
        @Pattern(regexp = "new|in_review|resolved|dismissed", message = "must be new, in_review, resolved or dismissed")
        String status,
        @Pattern(regexp = "low|normal|high", message = "must be low, normal or high") String priority,
        @Size(min = 3, max = 200, message = "must be 3 to 200 characters") String subject,
        @Size(min = 1, max = 5000, message = "must be 1 to 5000 characters") String message,
        Boolean privacyChecked) {

    public UpdateFeedbackRequest {
        subject = subject == null ? null : subject.strip();
        message = message == null ? null : message.strip();
    }

    @JsonIgnore
    @AssertTrue(message = "give at least one of status, priority, subject, message or privacyChecked")
    public boolean isAnythingToChange() {
        return status != null || priority != null || subject != null || message != null || privacyChecked != null;
    }
}
