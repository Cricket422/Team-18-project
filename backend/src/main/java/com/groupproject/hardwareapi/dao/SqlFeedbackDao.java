package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackFilter;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** PostgreSQL implementation of {@link FeedbackDao}. */
@Repository
@Profile("!in-memory")
public class SqlFeedbackDao implements FeedbackDao {

    static final String FEEDBACK_COLUMNS = """
            feedback_id, user_id, contact_email, category, computer_id, app_id, os, subject, message, page_url,
            status, priority, assigned_admin_id, created_at, updated_at, resolved_at, privacy_check_needed""";

    private static final String INSERT = """
            INSERT INTO app.feedback (user_id, contact_email, category, computer_id, app_id, os, subject, message,
                                      page_url)
            VALUES (:userId, :contactEmail, :category, :computerId, :appId, :os, :subject, :message, :pageUrl)
            RETURNING %s
            """.formatted(FEEDBACK_COLUMNS);

    private static final String ONE = "SELECT %s FROM app.feedback WHERE feedback_id = :id".formatted(FEEDBACK_COLUMNS);

    private static final String BY_USER = """
            SELECT %s FROM app.feedback WHERE user_id = :userId ORDER BY created_at DESC, feedback_id DESC
            """.formatted(FEEDBACK_COLUMNS);

    private static final String COMMENT_COLUMNS = "comment_id, feedback_id, author_id, body, is_internal, created_at";

    private static final String COMMENTS = """
            SELECT %s FROM app.feedback_comment
            WHERE feedback_id = :id AND (:includeInternal OR NOT is_internal)
            ORDER BY created_at, comment_id
            """.formatted(COMMENT_COLUMNS);

    private static final String INSERT_COMMENT = """
            INSERT INTO app.feedback_comment (feedback_id, author_id, body, is_internal)
            VALUES (:id, :authorId, :body, :internal)
            RETURNING %s
            """.formatted(COMMENT_COLUMNS);

    // The queue filter. Status uses IN (:statuses), which Spring expands into one parameter per value.
    private static final String FILTER = """
            WHERE status IN (:statuses)
              AND (CAST(:priority AS text) IS NULL OR priority = :priority)
              AND (CAST(:category AS text) IS NULL OR category = :category)
              AND (CAST(:assigneeId AS bigint) IS NULL OR assigned_admin_id = :assigneeId)
              AND (NOT :unassignedOnly OR assigned_admin_id IS NULL)
              AND (NOT :privacyCheckOnly OR privacy_check_needed)
            """;

    private static final String SEARCH = """
            SELECT %s FROM app.feedback
            %s
            ORDER BY CASE priority WHEN 'high' THEN 0 WHEN 'normal' THEN 1 ELSE 2 END, created_at, feedback_id
            LIMIT :limit OFFSET :offset
            """.formatted(FEEDBACK_COLUMNS, FILTER);

    private static final String COUNT = "SELECT count(*) FROM app.feedback " + FILTER;

    private static final String COUNT_COMMENTS =
            "SELECT count(*) FROM app.feedback_comment WHERE feedback_id = :id";

    private static final String UPDATE_STATUS = """
            UPDATE app.feedback
            SET status = :status, priority = :priority,
                resolved_at = CASE WHEN :status IN ('resolved', 'dismissed') THEN coalesce(resolved_at, now()) END
            WHERE feedback_id = :id
            RETURNING %s
            """.formatted(FEEDBACK_COLUMNS);

    private static final String SET_ASSIGNEE = """
            UPDATE app.feedback SET assigned_admin_id = :adminId WHERE feedback_id = :id RETURNING %s
            """.formatted(FEEDBACK_COLUMNS);

    private static final String UPDATE_TEXT = """
            UPDATE app.feedback SET subject = :subject, message = :message WHERE feedback_id = :id RETURNING %s
            """.formatted(FEEDBACK_COLUMNS);

    private static final String SET_PRIVACY_CHECK = """
            UPDATE app.feedback SET privacy_check_needed = :needed WHERE feedback_id = :id RETURNING %s
            """.formatted(FEEDBACK_COLUMNS);

    private static final String UPDATE_COMMENT = "UPDATE app.feedback_comment SET body = :body WHERE comment_id = :id";

    private static final String BY_SENDER = """
            SELECT %s FROM app.feedback
            WHERE user_id = :userId OR (CAST(:email AS text) IS NOT NULL AND lower(contact_email) = lower(:email))
            ORDER BY created_at DESC, feedback_id DESC
            """.formatted(FEEDBACK_COLUMNS);

    private static final String ANONYMISE = """
            UPDATE app.feedback
            SET subject = :subject, message = :message, user_id = NULL, contact_email = NULL,
                privacy_check_needed = true
            WHERE feedback_id = :id
            RETURNING %s
            """.formatted(FEEDBACK_COLUMNS);

    private static final String UNASSIGN_ADMIN =
            "UPDATE app.feedback SET assigned_admin_id = NULL WHERE assigned_admin_id = :adminId";

    static final RowMapper<FeedbackRow> FEEDBACK = (rs, n) -> new FeedbackRow(
            rs.getLong("feedback_id"), rs.getObject("user_id", Long.class), rs.getString("contact_email"),
            rs.getString("category"), rs.getString("computer_id"), rs.getObject("app_id", Integer.class),
            rs.getString("os"), rs.getString("subject"), rs.getString("message"), rs.getString("page_url"),
            rs.getString("status"), rs.getString("priority"), rs.getObject("assigned_admin_id", Long.class),
            rs.getObject("created_at", OffsetDateTime.class), rs.getObject("updated_at", OffsetDateTime.class),
            rs.getObject("resolved_at", OffsetDateTime.class), rs.getBoolean("privacy_check_needed"));

    private static final RowMapper<FeedbackCommentRow> COMMENT = (rs, n) -> new FeedbackCommentRow(
            rs.getLong("comment_id"), rs.getLong("feedback_id"), rs.getLong("author_id"), rs.getString("body"),
            rs.getBoolean("is_internal"), rs.getObject("created_at", OffsetDateTime.class));

    protected final NamedParameterJdbcTemplate jdbc;

    public SqlFeedbackDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public FeedbackRow create(NewFeedback f) {
        var params = new MapSqlParameterSource()
                .addValue("userId", f.userId())
                .addValue("contactEmail", f.contactEmail())
                .addValue("category", f.category())
                .addValue("computerId", f.computerId())
                .addValue("appId", f.appId())
                .addValue("os", f.os())
                .addValue("subject", f.subject())
                .addValue("message", f.message())
                .addValue("pageUrl", f.pageUrl());
        return jdbc.queryForObject(INSERT, params, FEEDBACK);
    }

    @Override
    public Optional<FeedbackRow> find(long feedbackId) {
        return jdbc.query(ONE, new MapSqlParameterSource("id", feedbackId), FEEDBACK).stream().findFirst();
    }

    @Override
    public List<FeedbackRow> findByUser(long userId) {
        return jdbc.query(BY_USER, new MapSqlParameterSource("userId", userId), FEEDBACK);
    }

    @Override
    public List<FeedbackCommentRow> findComments(long feedbackId, boolean includeInternal) {
        var params = new MapSqlParameterSource("id", feedbackId).addValue("includeInternal", includeInternal);
        return jdbc.query(COMMENTS, params, COMMENT);
    }

    @Override
    public FeedbackCommentRow addComment(long feedbackId, long authorId, String body, boolean internal) {
        var params = new MapSqlParameterSource("id", feedbackId)
                .addValue("authorId", authorId)
                .addValue("body", body)
                .addValue("internal", internal);
        return jdbc.queryForObject(INSERT_COMMENT, params, COMMENT);
    }

    private static MapSqlParameterSource filterParams(FeedbackFilter f) {
        var statuses = f.statuses() == null || f.statuses().isEmpty() ? FeedbackFilter.ALL_STATUSES : f.statuses();
        return new MapSqlParameterSource()
                .addValue("statuses", new ArrayList<>(statuses))
                .addValue("priority", f.priority())
                .addValue("category", f.category())
                .addValue("assigneeId", f.assigneeId())
                .addValue("unassignedOnly", f.unassignedOnly())
                .addValue("privacyCheckOnly", f.privacyCheckOnly())
                .addValue("limit", f.limit())
                .addValue("offset", f.offset());
    }

    @Override
    public List<FeedbackRow> search(FeedbackFilter filter) {
        return jdbc.query(SEARCH, filterParams(filter), FEEDBACK);
    }

    @Override
    public int count(FeedbackFilter filter) {
        Integer n = jdbc.queryForObject(COUNT, filterParams(filter), Integer.class);
        return n == null ? 0 : n;
    }

    @Override
    public int countComments(long feedbackId) {
        Integer n = jdbc.queryForObject(COUNT_COMMENTS, new MapSqlParameterSource("id", feedbackId), Integer.class);
        return n == null ? 0 : n;
    }

    @Override
    public Optional<FeedbackRow> updateStatusAndPriority(long feedbackId, String status, String priority) {
        var params = new MapSqlParameterSource("id", feedbackId).addValue("status", status).addValue("priority", priority);
        return jdbc.query(UPDATE_STATUS, params, FEEDBACK).stream().findFirst();
    }

    @Override
    public Optional<FeedbackRow> setAssignee(long feedbackId, Long adminId) {
        var params = new MapSqlParameterSource("id", feedbackId).addValue("adminId", adminId);
        return jdbc.query(SET_ASSIGNEE, params, FEEDBACK).stream().findFirst();
    }

    @Override
    public Optional<FeedbackRow> updateText(long feedbackId, String subject, String message) {
        var params = new MapSqlParameterSource("id", feedbackId).addValue("subject", subject).addValue("message", message);
        return jdbc.query(UPDATE_TEXT, params, FEEDBACK).stream().findFirst();
    }

    @Override
    public Optional<FeedbackRow> setPrivacyCheckNeeded(long feedbackId, boolean needed) {
        var params = new MapSqlParameterSource("id", feedbackId).addValue("needed", needed);
        return jdbc.query(SET_PRIVACY_CHECK, params, FEEDBACK).stream().findFirst();
    }

    @Override
    public void updateCommentBody(long commentId, String body) {
        jdbc.update(UPDATE_COMMENT, new MapSqlParameterSource("id", commentId).addValue("body", body));
    }

    @Override
    public List<FeedbackRow> findBySender(long userId, String email) {
        var params = new MapSqlParameterSource("userId", userId).addValue("email", email);
        return jdbc.query(BY_SENDER, params, FEEDBACK);
    }

    @Override
    public Optional<FeedbackRow> anonymise(long feedbackId, String subject, String message) {
        var params = new MapSqlParameterSource("id", feedbackId).addValue("subject", subject).addValue("message", message);
        return jdbc.query(ANONYMISE, params, FEEDBACK).stream().findFirst();
    }

    @Override
    public int unassignAdmin(long adminId) {
        return jdbc.update(UNASSIGN_ADMIN, new MapSqlParameterSource("adminId", adminId));
    }
}
