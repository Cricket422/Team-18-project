package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/**
 * One row of the admin feedback queue.
 *
 * @param privacyCheckNeeded true if the sender deleted their account and an admin should check the text for personal
 *                           details the automatic blanking missed
 */
public record AdminFeedbackSummary(long feedbackId, String category, String subject, String status, String priority,
                                   PersonRef sender, PersonRef assignedTo, String computerId, String appName,
                                   String os, int commentCount, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                                   boolean privacyCheckNeeded) {
}
