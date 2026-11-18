package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.model.SoftwareSubmissionRow;
import com.groupproject.hardwareapi.model.SubmissionRow;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** PostgreSQL implementation of {@link SoftwareSubmissionDao}. The entry is stored as jsonb. */
@Repository
@Profile("!in-memory")
public class SqlSoftwareSubmissionDao implements SoftwareSubmissionDao {

    private static final String COLUMNS = """
            submission_id, kind, app_name, app_id, entry::text AS entry, status, created_by, created_at, updated_by,
            updated_at, approved_by, approved_at, imported_at""";

    private static final String INSERT = """
            INSERT INTO app.software_submission (kind, app_name, app_id, entry, created_by, updated_by)
            VALUES (:kind, :appName, :appId, CAST(:entry AS jsonb), :adminId, :adminId)
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String ONE = "SELECT " + COLUMNS + " FROM app.software_submission WHERE submission_id = :id";

    private static final String LIST = """
            SELECT %s FROM app.software_submission WHERE status IN (:statuses)
            ORDER BY updated_at DESC, submission_id DESC LIMIT :limit OFFSET :offset
            """.formatted(COLUMNS);

    private static final String COUNT = "SELECT count(*) FROM app.software_submission WHERE status IN (:statuses)";

    private static final String UPDATE = """
            UPDATE app.software_submission
            SET kind = :kind, app_name = :appName, app_id = :appId, entry = CAST(:entry AS jsonb), status = 'draft',
                updated_by = :adminId, updated_at = now(), approved_by = NULL, approved_at = NULL
            WHERE submission_id = :id AND status <> 'imported'
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String APPROVE = """
            UPDATE app.software_submission
            SET status = 'approved', approved_by = :adminId, approved_at = now(), updated_at = now()
            WHERE submission_id = :id AND status = 'draft'
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String MARK_IMPORTED = """
            UPDATE app.software_submission
            SET status = 'imported', app_id = :appId, imported_at = now(), updated_at = now()
            WHERE submission_id = :id AND status = 'approved'
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String DELETE =
            "DELETE FROM app.software_submission WHERE submission_id = :id AND status <> 'imported'";

    private static final RowMapper<SoftwareSubmissionRow> ROW = (rs, n) -> new SoftwareSubmissionRow(
            rs.getLong("submission_id"), rs.getString("kind"), rs.getString("app_name"),
            rs.getObject("app_id", Integer.class), rs.getString("entry"), rs.getString("status"),
            rs.getLong("created_by"), rs.getObject("created_at", OffsetDateTime.class), rs.getLong("updated_by"),
            rs.getObject("updated_at", OffsetDateTime.class), rs.getObject("approved_by", Long.class),
            rs.getObject("approved_at", OffsetDateTime.class), rs.getObject("imported_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlSoftwareSubmissionDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource id(long submissionId) {
        return new MapSqlParameterSource("id", submissionId);
    }

    private static List<String> statuses(Set<String> statuses) {
        return new ArrayList<>(statuses == null || statuses.isEmpty()
                ? Set.of(SubmissionRow.DRAFT, SubmissionRow.APPROVED, SubmissionRow.IMPORTED) : statuses);
    }

    static ConflictException nameTaken(String appName) {
        return new ConflictException("Another open software submission is already about '" + appName
                + "'. Finish or delete that one first.");
    }

    private static MapSqlParameterSource entry(MapSqlParameterSource p, String kind, String appName, Integer appId,
                                               String entryJson, long adminId) {
        return p.addValue("kind", kind).addValue("appName", appName).addValue("appId", appId, Types.INTEGER)
                .addValue("entry", entryJson).addValue("adminId", adminId);
    }

    @Override
    public SoftwareSubmissionRow create(String kind, String appName, Integer appId, String entryJson, long adminId) {
        try {
            return jdbc.queryForObject(INSERT, entry(new MapSqlParameterSource(), kind, appName, appId, entryJson,
                    adminId), ROW);
        } catch (DuplicateKeyException e) {
            throw nameTaken(appName);
        }
    }

    @Override
    public Optional<SoftwareSubmissionRow> find(long submissionId) {
        return jdbc.query(ONE, id(submissionId), ROW).stream().findFirst();
    }

    @Override
    public List<SoftwareSubmissionRow> list(Set<String> statuses, int limit, int offset) {
        var params = new MapSqlParameterSource("statuses", statuses(statuses)).addValue("limit", limit)
                .addValue("offset", offset);
        return jdbc.query(LIST, params, ROW);
    }

    @Override
    public int count(Set<String> statuses) {
        Integer n = jdbc.queryForObject(COUNT, new MapSqlParameterSource("statuses", statuses(statuses)), Integer.class);
        return n == null ? 0 : n;
    }

    @Override
    public Optional<SoftwareSubmissionRow> update(long submissionId, String kind, String appName, Integer appId,
                                                  String entryJson, long adminId) {
        try {
            return jdbc.query(UPDATE, entry(id(submissionId), kind, appName, appId, entryJson, adminId), ROW)
                    .stream().findFirst();
        } catch (DuplicateKeyException e) {
            throw nameTaken(appName);
        }
    }

    @Override
    public Optional<SoftwareSubmissionRow> approve(long submissionId, long adminId) {
        return jdbc.query(APPROVE, id(submissionId).addValue("adminId", adminId), ROW).stream().findFirst();
    }

    @Override
    public Optional<SoftwareSubmissionRow> markImported(long submissionId, int appId) {
        return jdbc.query(MARK_IMPORTED, id(submissionId).addValue("appId", appId), ROW).stream().findFirst();
    }

    @Override
    public boolean delete(long submissionId) {
        return jdbc.update(DELETE, id(submissionId)) == 1;
    }
}
