package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackFilter;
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
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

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
                FeedbackRow.PRIORITY_NORMAL, null, now, now, null, false);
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

    private Stream<FeedbackRow> matching(FeedbackFilter f) {
        Set<String> statuses = f.statuses() == null || f.statuses().isEmpty() ? FeedbackFilter.ALL_STATUSES : f.statuses();
        return feedback.stream()
                .filter(r -> statuses.contains(r.status()))
                .filter(r -> f.priority() == null || f.priority().equals(r.priority()))
                .filter(r -> f.category() == null || f.category().equals(r.category()))
                .filter(r -> f.assigneeId() == null || f.assigneeId().equals(r.assignedAdminId()))
                .filter(r -> !f.unassignedOnly() || r.assignedAdminId() == null)
                .filter(r -> !f.privacyCheckOnly() || r.privacyCheckNeeded());
    }

    private static int priorityRank(String priority) {
        return switch (priority) {
            case "high" -> 0;
            case "normal" -> 1;
            default -> 2;
        };
    }

    @Override
    public synchronized List<FeedbackRow> search(FeedbackFilter filter) {
        return matching(filter)
                .sorted(Comparator.comparingInt((FeedbackRow r) -> priorityRank(r.priority()))
                        .thenComparing(FeedbackRow::createdAt).thenComparingLong(FeedbackRow::feedbackId))
                .skip(filter.offset()).limit(filter.limit())
                .toList();
    }

    @Override
    public synchronized int count(FeedbackFilter filter) {
        return (int) matching(filter).count();
    }

    @Override
    public synchronized int countComments(long feedbackId) {
        return (int) comments.stream().filter(c -> c.feedbackId() == feedbackId).count();
    }

    @Override
    public synchronized Optional<FeedbackRow> updateStatusAndPriority(long feedbackId, String status, String priority) {
        boolean closed = status.equals("resolved") || status.equals("dismissed");
        return replace(feedbackId, r -> new FeedbackRow(r.feedbackId(), r.userId(), r.contactEmail(), r.category(),
                r.computerId(), r.appId(), r.os(), r.subject(), r.message(), r.pageUrl(), status, priority,
                r.assignedAdminId(), r.createdAt(), now(), closed ? Objects.requireNonNullElse(r.resolvedAt(), now()) : null,
                r.privacyCheckNeeded()));
    }

    @Override
    public synchronized Optional<FeedbackRow> setAssignee(long feedbackId, Long adminId) {
        return replace(feedbackId, r -> new FeedbackRow(r.feedbackId(), r.userId(), r.contactEmail(), r.category(),
                r.computerId(), r.appId(), r.os(), r.subject(), r.message(), r.pageUrl(), r.status(), r.priority(),
                adminId, r.createdAt(), now(), r.resolvedAt(), r.privacyCheckNeeded()));
    }

    @Override
    public synchronized Optional<FeedbackRow> updateText(long feedbackId, String subject, String message) {
        return replace(feedbackId, r -> new FeedbackRow(r.feedbackId(), r.userId(), r.contactEmail(), r.category(),
                r.computerId(), r.appId(), r.os(), subject, message, r.pageUrl(), r.status(), r.priority(),
                r.assignedAdminId(), r.createdAt(), now(), r.resolvedAt(), r.privacyCheckNeeded()));
    }

    @Override
    public synchronized Optional<FeedbackRow> setPrivacyCheckNeeded(long feedbackId, boolean needed) {
        return replace(feedbackId, r -> new FeedbackRow(r.feedbackId(), r.userId(), r.contactEmail(), r.category(),
                r.computerId(), r.appId(), r.os(), r.subject(), r.message(), r.pageUrl(), r.status(), r.priority(),
                r.assignedAdminId(), r.createdAt(), now(), r.resolvedAt(), needed));
    }

    @Override
    public synchronized void updateCommentBody(long commentId, String body) {
        comments.replaceAll(c -> c.commentId() != commentId ? c
                : new FeedbackCommentRow(c.commentId(), c.feedbackId(), c.authorId(), body, c.internal(), c.createdAt()));
    }

    @Override
    public synchronized List<FeedbackRow> findBySender(long userId, String email) {
        return feedback.stream()
                .filter(f -> Objects.equals(f.userId(), userId)
                        || (email != null && f.contactEmail() != null && f.contactEmail().equalsIgnoreCase(email)))
                .sorted(Comparator.comparing(FeedbackRow::createdAt).thenComparingLong(FeedbackRow::feedbackId)
                        .reversed())
                .toList();
    }

    @Override
    public synchronized Optional<FeedbackRow> anonymise(long feedbackId, String subject, String message) {
        return replace(feedbackId, r -> new FeedbackRow(r.feedbackId(), null, null, r.category(), r.computerId(),
                r.appId(), r.os(), subject, message, r.pageUrl(), r.status(), r.priority(), r.assignedAdminId(),
                r.createdAt(), now(), r.resolvedAt(), true));
    }

    @Override
    public synchronized int unassignAdmin(long adminId) {
        List<Long> ids = feedback.stream().filter(f -> Objects.equals(f.assignedAdminId(), adminId))
                .map(FeedbackRow::feedbackId).toList();
        ids.forEach(id -> setAssignee(id, null));
        return ids.size();
    }

    private Optional<FeedbackRow> replace(long feedbackId, UnaryOperator<FeedbackRow> change) {
        for (int i = 0; i < feedback.size(); i++) {
            if (feedback.get(i).feedbackId() == feedbackId) {
                FeedbackRow updated = change.apply(feedback.get(i));
                feedback.set(i, updated);
                return Optional.of(updated);
            }
        }
        return Optional.empty();
    }

    protected static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
