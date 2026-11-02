package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/feedback. Only category, subject and message are required. Example:
 * <pre>
 * {"category": "incorrect_result", "subject": "Flight Simulator verdict looks wrong",
 *  "message": "I upgraded the GPU and it runs fine.", "computerId": "C063",
 *  "appName": "Microsoft Flight Simulator 2024", "os": "Windows"}
 * </pre>
 *
 * @param computerId   the catalogue computer the feedback is about, e.g. "C063"
 * @param appName      the app it's about, exactly as in GET /api/applications
 * @param os           Windows, macOS or Linux; only together with appName (a verdict is for one app on one OS)
 * @param pageUrl      the page the user was on, so admins can see what they saw
 * @param contactEmail lets an admin reply to someone who isn't logged in; ignored when logged in
 */
public record FeedbackRequest(
        @NotBlank(message = "category is required")
        @Pattern(regexp = "incorrect_result|missing_software|missing_computer|data_error|website_bug|suggestion|other",
                 message = "must be incorrect_result, missing_software, missing_computer, data_error, website_bug, "
                         + "suggestion or other") String category,
        @NotBlank(message = "subject is required")
        @Size(min = 3, max = 200, message = "must be 3 to 200 characters") String subject,
        @NotBlank(message = "message is required")
        @Size(max = 5000, message = "must be at most 5000 characters") String message,
        @Size(max = 10, message = "must be at most 10 characters") String computerId,
        @Size(max = 200, message = "must be at most 200 characters") String appName,
        @Pattern(regexp = "Windows|macOS|Linux", message = "must be Windows, macOS or Linux") String os,
        @Size(max = 500, message = "must be at most 500 characters") String pageUrl,
        @Email(message = "must be a valid email address")
        @Size(max = 254, message = "must be at most 254 characters") String contactEmail) {

    public FeedbackRequest {
        category = trim(category);
        subject = trim(subject);
        message = message == null || message.isBlank() ? null : message.strip();
        computerId = computerId == null || computerId.isBlank() ? null : computerId.trim().toUpperCase();
        appName = trim(appName);
        os = trim(os);
        pageUrl = trim(pageUrl);
        contactEmail = contactEmail == null || contactEmail.isBlank() ? null : contactEmail.trim().toLowerCase();
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
