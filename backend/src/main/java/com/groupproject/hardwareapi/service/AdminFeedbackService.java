package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AdminCommentRequest;
import com.groupproject.hardwareapi.dto.AdminFeedbackDetail;
import com.groupproject.hardwareapi.dto.AdminFeedbackPage;
import com.groupproject.hardwareapi.dto.UpdateFeedbackRequest;
import com.groupproject.hardwareapi.model.FeedbackFilter;

/** The admin side of feedback: the queue, and handling one report. Callers must already have checked the admin. */
public interface AdminFeedbackService {

    AdminFeedbackPage queue(FeedbackFilter filter);

    /** @throws com.groupproject.hardwareapi.exception.NotFoundException if there's no such report */
    AdminFeedbackDetail detail(long feedbackId);

    /** Changes any of the status, priority, subject and message, and/or marks the privacy check as done. */
    AdminFeedbackDetail update(long feedbackId, UpdateFeedbackRequest request);

    /**
     * Replaces the text of a reply or note on this report (for blanking personal details).
     *
     * @throws com.groupproject.hardwareapi.exception.NotFoundException if the report has no such comment
     */
    AdminFeedbackDetail editComment(long feedbackId, long commentId, String body);

    /**
     * Gives the report to an admin.
     *
     * @throws com.groupproject.hardwareapi.exception.InvalidFieldException if that account isn't an active admin
     */
    AdminFeedbackDetail assign(long feedbackId, long adminId);

    AdminFeedbackDetail unassign(long feedbackId);

    /** Adds a reply (the sender sees it) or an internal note (admins only) by this admin. */
    AdminFeedbackDetail comment(long feedbackId, long authorId, AdminCommentRequest request);
}
