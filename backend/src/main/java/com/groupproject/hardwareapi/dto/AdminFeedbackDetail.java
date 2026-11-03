package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** Everything about one report, for admins: including internal notes and the sender's contact details. */
public record AdminFeedbackDetail(long feedbackId, String category, String subject, String message, String status,
                                  String priority, PersonRef sender, PersonRef assignedTo, String computerId,
                                  String appName, String os, String pageUrl, OffsetDateTime createdAt,
                                  OffsetDateTime updatedAt, OffsetDateTime resolvedAt, List<Comment> comments) {

    /** @param internal true = only admins see it; false = a reply the sender sees */
    public record Comment(long commentId, PersonRef author, String body, boolean internal,
                          OffsetDateTime createdAt) {
    }
}
