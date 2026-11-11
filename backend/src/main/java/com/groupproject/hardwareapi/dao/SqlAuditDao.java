package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.AuditRow;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

/** PostgreSQL implementation of {@link AuditDao}. */
@Repository
@Profile("!in-memory")
public class SqlAuditDao implements AuditDao {

    private static final String COLUMNS = "audit_id, admin_id, action, target_user_id, submission_id, details, created_at";

    private static final String INSERT = """
            INSERT INTO app.admin_audit_log (admin_id, action, target_user_id, submission_id, details)
            VALUES (:adminId, :action, :targetUserId, :submissionId, :details)
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String FILTER = """
            WHERE (CAST(:targetUserId AS bigint) IS NULL OR target_user_id = :targetUserId)
              AND (CAST(:submissionId AS bigint) IS NULL OR submission_id = :submissionId)
              AND (CAST(:adminId AS bigint) IS NULL OR admin_id = :adminId)
            """;

    private static final String FIND = "SELECT " + COLUMNS + " FROM app.admin_audit_log " + FILTER
            + " ORDER BY created_at DESC, audit_id DESC LIMIT :limit OFFSET :offset";

    private static final String COUNT = "SELECT count(*) FROM app.admin_audit_log " + FILTER;

    private static final RowMapper<AuditRow> ROW = (rs, n) -> new AuditRow(
            rs.getLong("audit_id"), rs.getLong("admin_id"), rs.getString("action"),
            rs.getObject("target_user_id", Long.class), rs.getObject("submission_id", Long.class), rs.getString("details"),
            rs.getObject("created_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlAuditDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public AuditRow record(long adminId, String action, Long targetUserId, Long submissionId, String details) {
        var params = new MapSqlParameterSource("adminId", adminId)
                .addValue("action", action)
                .addValue("targetUserId", targetUserId)
                .addValue("submissionId", submissionId)
                .addValue("details", details);
        return jdbc.queryForObject(INSERT, params, ROW);
    }

    private static MapSqlParameterSource filter(Long targetUserId, Long submissionId, Long adminId) {
        return new MapSqlParameterSource("targetUserId", targetUserId).addValue("submissionId", submissionId)
                .addValue("adminId", adminId);
    }

    @Override
    public List<AuditRow> find(Long targetUserId, Long submissionId, Long adminId, int limit, int offset) {
        return jdbc.query(FIND, filter(targetUserId, submissionId, adminId).addValue("limit", limit)
                .addValue("offset", offset), ROW);
    }

    @Override
    public int count(Long targetUserId, Long submissionId, Long adminId) {
        Integer n = jdbc.queryForObject(COUNT, filter(targetUserId, submissionId, adminId), Integer.class);
        return n == null ? 0 : n;
    }

    @Override
    public int eraseDetails(long userId) {
        // app.erase_audit_details() (02_app_schema.sql) is the only way the website's login may change the log
        Integer n = jdbc.queryForObject("SELECT app.erase_audit_details(:id)", new MapSqlParameterSource("id", userId),
                Integer.class);
        return n == null ? 0 : n;
    }
}
