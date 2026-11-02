package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * A feedback report as its sender sees it: what they sent, where it's up to, and the admins' replies (never the
 * admins' internal notes).
 *
 * @param status  new, in_review, resolved or dismissed
 * @param replies replies from the admins, oldest first
 */
public record FeedbackView(long feedbackId, String category, String subject, String message, String computerId,
                           String appName, String os, String status, OffsetDateTime createdAt,
                           OffsetDateTime updatedAt, OffsetDateTime resolvedAt, List<Reply> replies) {

    /** @param from the replying admin's display name */
    public record Reply(String from, String body, OffsetDateTime createdAt) {
    }
}
