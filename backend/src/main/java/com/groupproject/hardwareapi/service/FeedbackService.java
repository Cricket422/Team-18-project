package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.FeedbackRequest;
import com.groupproject.hardwareapi.dto.FeedbackView;

import java.util.List;

/** Sending feedback, and senders following up on what they sent. */
public interface FeedbackService {

    /** A stored report, and whether this request stored it (false: the same report had just been sent). */
    record Sent(FeedbackView report, boolean created) { }

    /** How long an identical report from the same account counts as a repeat of the first one. */
    java.time.Duration REPEAT_WINDOW = java.time.Duration.ofMinutes(10);

    /**
     * Stores a report. {@code userId} is null when the sender isn't logged in; then a contact email may be given.
     * If the same account sent an identical report (same category, subject, message, computer, app and OS) within
     * {@link #REPEAT_WINDOW}, that one is returned instead (created = false), so a retried request can't store it
     * twice. Logged-out reports can't be told apart by sender, so they're always stored.
     *
     * @throws com.groupproject.hardwareapi.exception.InvalidFieldException for an unknown computer or app, or an OS
     *                                                                      without an app
     */
    Sent submit(Long userId, FeedbackRequest request);

    /** Everything this user has sent, newest first. */
    List<FeedbackView> sentBy(long userId);

    /**
     * One report this user sent, with the admins' replies.
     *
     * @throws com.groupproject.hardwareapi.exception.NotFoundException if it doesn't exist or someone else sent it
     */
    FeedbackView sentBy(long userId, long feedbackId);
}
