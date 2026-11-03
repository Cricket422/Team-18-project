package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.DuplicateModelException;
import com.groupproject.hardwareapi.model.SubmissionRow;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** PostgreSQL implementation of {@link SubmissionDao}. The entry is stored as jsonb. */
@Repository
@Profile("!in-memory")
public class SqlSubmissionDao implements SubmissionDao {

    private static final String COLUMNS = """
            submission_id, model, entry::text AS entry, status, created_by, created_at, updated_by, updated_at,
            approved_by, approved_at, computer_id, imported_at""";

    private static final String INSERT = """
            INSERT INTO app.hardware_submission (model, entry, created_by, updated_by)
            VALUES (:model, CAST(:entry AS jsonb), :adminId, :adminId)
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String ONE = "SELECT " + COLUMNS + " FROM app.hardware_submission WHERE submission_id = :id";

    private static final String LIST = """
            SELECT %s FROM app.hardware_submission WHERE status IN (:statuses)
            ORDER BY updated_at DESC, submission_id DESC LIMIT :limit OFFSET :offset
            """.formatted(COLUMNS);

    private static final String COUNT = "SELECT count(*) FROM app.hardware_submission WHERE status IN (:statuses)";

    private static final String UPDATE = """
            UPDATE app.hardware_submission
            SET model = :model, entry = CAST(:entry AS jsonb), status = 'draft', updated_by = :adminId,
                updated_at = now(), approved_by = NULL, approved_at = NULL
            WHERE submission_id = :id AND status <> 'imported'
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String APPROVE = """
            UPDATE app.hardware_submission
            SET status = 'approved', approved_by = :adminId, approved_at = now(), updated_at = now()
            WHERE submission_id = :id AND status = 'draft'
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String MARK_IMPORTED = """
            UPDATE app.hardware_submission
            SET status = 'imported', computer_id = :computerId, imported_at = now(), updated_at = now()
            WHERE submission_id = :id AND status = 'approved'
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String DELETE =
            "DELETE FROM app.hardware_submission WHERE submission_id = :id AND status <> 'imported'";

    private static final RowMapper<SubmissionRow> ROW = (rs, n) -> new SubmissionRow(
            rs.getLong("submission_id"), rs.getString("model"), rs.getString("entry"), rs.getString("status"),
            rs.getLong("created_by"), rs.getObject("created_at", OffsetDateTime.class), rs.getLong("updated_by"),
            rs.getObject("updated_at", OffsetDateTime.class), rs.getObject("approved_by", Long.class),
            rs.getObject("approved_at", OffsetDateTime.class), rs.getString("computer_id"),
            rs.getObject("imported_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlSubmissionDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource id(long submissionId) {
        return new MapSqlParameterSource("id", submissionId);
    }

    private static List<String> statuses(Set<String> statuses) {
        return new ArrayList<>(statuses == null || statuses.isEmpty()
                ? Set.of(SubmissionRow.DRAFT, SubmissionRow.APPROVED, SubmissionRow.IMPORTED) : statuses);
    }

    @Override
    public SubmissionRow create(String model, String entryJson, long adminId) {
        var params = new MapSqlParameterSource("model", model).addValue("entry", entryJson).addValue("adminId", adminId);
        try {
            return jdbc.queryForObject(INSERT, params, ROW);
        } catch (DuplicateKeyException e) {
            throw new DuplicateModelException(model);
        }
    }

    @Override
    public Optional<SubmissionRow> find(long submissionId) {
        return jdbc.query(ONE, id(submissionId), ROW).stream().findFirst();
    }

    @Override
    public List<SubmissionRow> list(Set<String> statuses, int limit, int offset) {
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
    public Optional<SubmissionRow> update(long submissionId, String model, String entryJson, long adminId) {
        var params = id(submissionId).addValue("model", model).addValue("entry", entryJson).addValue("adminId", adminId);
        try {
            return jdbc.query(UPDATE, params, ROW).stream().findFirst();
        } catch (DuplicateKeyException e) {
            throw new DuplicateModelException(model);
        }
    }

    @Override
    public Optional<SubmissionRow> approve(long submissionId, long adminId) {
        return jdbc.query(APPROVE, id(submissionId).addValue("adminId", adminId), ROW).stream().findFirst();
    }

    @Override
    public Optional<SubmissionRow> markImported(long submissionId, String computerId) {
        return jdbc.query(MARK_IMPORTED, id(submissionId).addValue("computerId", computerId), ROW).stream().findFirst();
    }

    @Override
    public boolean delete(long submissionId) {
        return jdbc.update(DELETE, id(submissionId)) == 1;
    }
}
