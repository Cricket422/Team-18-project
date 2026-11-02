package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackFilter;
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

    // ------------------------------------------------------------------ the admin queue

    /**
     * Reports matching the filter, most urgent first: high priority before normal before low, then oldest first.
     * Applies the filter's limit and offset.
     */
    List<FeedbackRow> search(FeedbackFilter filter);

    /** How many reports match the filter in total (ignoring limit and offset). */
    int count(FeedbackFilter filter);

    /** How many comments a report has, including internal notes. */
    int countComments(long feedbackId);

    /**
     * Sets the status and priority. resolved_at is set when the status becomes resolved or dismissed (kept if it
     * already was) and cleared otherwise. Empty if there's no such report.
     */
    Optional<FeedbackRow> updateStatusAndPriority(long feedbackId, String status, String priority);

    /** Assigns the report to an admin, or to nobody ({@code null}). Empty if there's no such report. */
    Optional<FeedbackRow> setAssignee(long feedbackId, Long adminId);
}
