package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** PostgreSQL implementation of {@link FeedbackDao}. */
@Repository
@Profile("!in-memory")
public class SqlFeedbackDao implements FeedbackDao {

    static final String FEEDBACK_COLUMNS = """
            feedback_id, user_id, contact_email, category, computer_id, app_id, os, subject, message, page_url,
            status, priority, assigned_admin_id, created_at, updated_at, resolved_at""";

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

    static final RowMapper<FeedbackRow> FEEDBACK = (rs, n) -> new FeedbackRow(
            rs.getLong("feedback_id"), rs.getObject("user_id", Long.class), rs.getString("contact_email"),
            rs.getString("category"), rs.getString("computer_id"), rs.getObject("app_id", Integer.class),
            rs.getString("os"), rs.getString("subject"), rs.getString("message"), rs.getString("page_url"),
            rs.getString("status"), rs.getString("priority"), rs.getObject("assigned_admin_id", Long.class),
            rs.getObject("created_at", OffsetDateTime.class), rs.getObject("updated_at", OffsetDateTime.class),
            rs.getObject("resolved_at", OffsetDateTime.class));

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
}
