package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;

import java.util.List;
import java.util.Optional;

/**
 * Feedback reports (app.feedback) and the comments on them (app.feedback_comment).
 * {@link SqlFeedbackDao} and {@link InMemoryFeedbackDao}, checked against each other by FeedbackDaoContractTest.
 */
public interface FeedbackDao {

    /** Stores a new report with status "new" and priority "normal". */
    FeedbackRow create(NewFeedback feedback);

    /** One report, or empty. */
    Optional<FeedbackRow> find(long feedbackId);

    /** Everything one user has sent, newest first. */
    List<FeedbackRow> findByUser(long userId);

    /** The comments on a report, oldest first. Internal (admin-only) notes are left out unless asked for. */
    List<FeedbackCommentRow> findComments(long feedbackId, boolean includeInternal);

    /** Adds a comment to a report. */
    FeedbackCommentRow addComment(long feedbackId, long authorId, String body, boolean internal);
}
