package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Feedback kept in lists, for the "in-memory" profile (lost on restart). Mirrors {@link SqlFeedbackDao}. */
@Repository
@Profile("in-memory")
public class InMemoryFeedbackDao implements FeedbackDao {

    protected final List<FeedbackRow> feedback = new ArrayList<>();
    protected final List<FeedbackCommentRow> comments = new ArrayList<>();
    private long nextFeedbackId = 1;
    private long nextCommentId = 1;

    @Override
    public synchronized FeedbackRow create(NewFeedback f) {
        OffsetDateTime now = now();
        FeedbackRow row = new FeedbackRow(nextFeedbackId++, f.userId(), f.contactEmail(), f.category(),
                f.computerId(), f.appId(), f.os(), f.subject(), f.message(), f.pageUrl(), FeedbackRow.STATUS_NEW,
                FeedbackRow.PRIORITY_NORMAL, null, now, now, null);
        feedback.add(row);
        return row;
    }

    @Override
    public synchronized Optional<FeedbackRow> find(long feedbackId) {
        return feedback.stream().filter(f -> f.feedbackId() == feedbackId).findFirst();
    }

    @Override
    public synchronized List<FeedbackRow> findByUser(long userId) {
        return feedback.stream().filter(f -> Objects.equals(f.userId(), userId))
                .sorted(Comparator.comparing(FeedbackRow::createdAt).thenComparingLong(FeedbackRow::feedbackId)
                        .reversed())
                .toList();
    }

    @Override
    public synchronized List<FeedbackCommentRow> findComments(long feedbackId, boolean includeInternal) {
        return comments.stream()
                .filter(c -> c.feedbackId() == feedbackId && (includeInternal || !c.internal()))
                .sorted(Comparator.comparing(FeedbackCommentRow::createdAt)
                        .thenComparingLong(FeedbackCommentRow::commentId))
                .toList();
    }

    @Override
    public synchronized FeedbackCommentRow addComment(long feedbackId, long authorId, String body, boolean internal) {
        if (find(feedbackId).isEmpty()) {
            throw new IllegalArgumentException("No feedback " + feedbackId);   // the SQL version fails on the foreign key
        }
        FeedbackCommentRow row = new FeedbackCommentRow(nextCommentId++, feedbackId, authorId, body, internal, now());
        comments.add(row);
        return row;
    }

    protected static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
