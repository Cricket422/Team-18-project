package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.FeedbackRequest;
import com.groupproject.hardwareapi.dto.FeedbackView;

import java.util.List;

/** Sending feedback, and senders following up on what they sent. */
public interface FeedbackService {

    /**
     * Stores a report. {@code userId} is null when the sender isn't logged in; then a contact email may be given.
     *
     * @throws com.groupproject.hardwareapi.exception.InvalidFieldException for an unknown computer or app, or an OS
     *                                                                      without an app
     */
    FeedbackView submit(Long userId, FeedbackRequest request);

    /** Everything this user has sent, newest first. */
    List<FeedbackView> sentBy(long userId);

    /**
     * One report this user sent, with the admins' replies.
     *
     * @throws com.groupproject.hardwareapi.exception.NotFoundException if it doesn't exist or someone else sent it
     */
    FeedbackView sentBy(long userId, long feedbackId);
}
