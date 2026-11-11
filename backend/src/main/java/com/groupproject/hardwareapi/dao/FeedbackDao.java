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

    /** Replaces the subject and message (an admin blanking personal details). Empty if there's no such report. */
    Optional<FeedbackRow> updateText(long feedbackId, String subject, String message);

    /** Marks the report as needing, or no longer needing, a privacy check. Empty if there's no such report. */
    Optional<FeedbackRow> setPrivacyCheckNeeded(long feedbackId, boolean needed);

    /** Replaces a comment's text (for blanking personal details). */
    void updateCommentBody(long commentId, String body);

    // ------------------------------------------------------------------ when an account is deleted

    /**
     * Everything a person sent: reports from their account, and reports sent while logged out that left their email
     * as the contact address (ignoring case). Newest first.
     */
    List<FeedbackRow> findBySender(long userId, String email);

    /**
     * Keeps a report but cuts it off from its sender: replaces the subject and message (already blanked), removes
     * the link to the account and the contact email, and marks it as needing a privacy check.
     * Empty if there's no such report.
     */
    Optional<FeedbackRow> anonymise(long feedbackId, String subject, String message);

    /** Unassigns every report assigned to this admin, so it goes back to the queue. How many there were. */
    int unassignAdmin(long adminId);
}
