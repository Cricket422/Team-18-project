package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.feedback.
 *
 * @param userId          who sent it; null if sent while logged out
 * @param contactEmail    optional reply address from a logged-out sender
 * @param category        incorrect_result, missing_software, missing_computer, data_error, website_bug, suggestion
 *                        or other
 * @param computerId      the catalogue computer it's about, if any
 * @param appId           the app it's about, if any
 * @param os              Windows, macOS or Linux; only with an app (a verdict is per app and OS)
 * @param status          new, in_review, resolved or dismissed
 * @param priority        low, normal or high
 * @param assignedAdminId the admin handling it, if any
 * @param resolvedAt      set exactly when the status is resolved or dismissed
 * @param privacyCheckNeeded true once the sender deleted their account: the obvious personal details were blanked
 *                        automatically, and an admin should check the rest of the text
 */
public record FeedbackRow(long feedbackId, Long userId, String contactEmail, String category, String computerId,
                          Integer appId, String os, String subject, String message, String pageUrl, String status,
                          String priority, Long assignedAdminId, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                          OffsetDateTime resolvedAt, boolean privacyCheckNeeded) {

    public static final String STATUS_NEW = "new";
    public static final String PRIORITY_NORMAL = "normal";
}
