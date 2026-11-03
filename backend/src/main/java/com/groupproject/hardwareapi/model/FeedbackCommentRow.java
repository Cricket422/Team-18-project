package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.feedback_comment.
 *
 * @param internal true = a note only admins can see; false = a reply the sender can see
 */
public record FeedbackCommentRow(long commentId, long feedbackId, long authorId, String body, boolean internal,
                                 OffsetDateTime createdAt) {
}
