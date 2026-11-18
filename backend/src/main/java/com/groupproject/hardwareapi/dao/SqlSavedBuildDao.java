package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.model.BuildChangeRow;
import com.groupproject.hardwareapi.model.BuildEdit;
import com.groupproject.hardwareapi.model.BuildPartRef;
import com.groupproject.hardwareapi.model.SavedBuildRow;
import com.groupproject.hardwareapi.service.Clocks;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * PostgreSQL implementation of {@link SavedBuildDao}. Every statement filters on user_id (parts and history through
 * their build), so a guessed build ID reaches nothing. A build, its parts and its history are saved in one
 * transaction.
 */
@Repository
@Profile("!in-memory")
public class SqlSavedBuildDao implements SavedBuildDao {

    private static final String SLOT_ORDER = "array_position(CAST(:slots AS text[]), p.slot), p.position";

    private static final String BUILDS = """
            SELECT build_id, name, created_at, updated_at FROM app.saved_build
            WHERE user_id = :userId AND (CAST(:id AS bigint) IS NULL OR build_id = :id)
            ORDER BY build_id DESC
            """;

    private static final String PARTS = """
            SELECT p.build_id, p.slot, p.position, p.part_id
            FROM app.saved_build_part p JOIN app.saved_build b USING (build_id)
            WHERE b.user_id = :userId AND (CAST(:id AS bigint) IS NULL OR b.build_id = :id)
            ORDER BY p.build_id, %s
            """.formatted(SLOT_ORDER);

    private static final String INSERT_BUILD = """
            INSERT INTO app.saved_build (user_id, name) VALUES (:userId, :name) RETURNING build_id
            """;

    private static final String INSERT_PART = """
            INSERT INTO app.saved_build_part (build_id, slot, position, part_id)
            VALUES (:buildId, :slot, :position, CAST(:partId AS uuid))
            """;

    private static final String RENAME = """
            UPDATE app.saved_build SET name = :name WHERE user_id = :userId AND build_id = :id
            """;

    private static final String DELETE_PARTS = "DELETE FROM app.saved_build_part WHERE build_id = :id";

    private static final String INSERT_CHANGE = """
            INSERT INTO app.saved_build_change (build_id, changed_at, change, slot, old_part_id, new_part_id,
                                                old_name, new_name)
            VALUES (:buildId, :changedAt, :change, :slot, CAST(:oldPartId AS uuid), CAST(:newPartId AS uuid),
                    :oldName, :newName)
            """;

    private static final String CHANGES = """
            SELECT c.change_id, c.changed_at, c.change, c.slot, c.old_part_id, c.new_part_id, c.old_name, c.new_name
            FROM app.saved_build_change c JOIN app.saved_build b USING (build_id)
            WHERE b.user_id = :userId AND b.build_id = :id
            ORDER BY c.changed_at DESC, c.change_id
            """;

    private static final String DELETE_BUILD =
            "DELETE FROM app.saved_build WHERE user_id = :userId AND build_id = :id";

    private final NamedParameterJdbcTemplate jdbc;

    public SqlSavedBuildDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource params(long userId, Long buildId) {
        return new MapSqlParameterSource("userId", userId).addValue("id", buildId)
                .addValue("slots", PcPart.TYPES.toArray(String[]::new));
    }

    @Override
    public List<SavedBuildRow> findBuilds(long userId) {
        return load(userId, null);
    }

    @Override
    public Optional<SavedBuildRow> findBuild(long userId, long buildId) {
        return load(userId, buildId).stream().findFirst();
    }

    private List<SavedBuildRow> load(long userId, Long buildId) {
        MapSqlParameterSource params = params(userId, buildId);
        Map<Long, List<BuildPartRef>> parts = new LinkedHashMap<>();
        jdbc.query(PARTS, params, rs -> {
            parts.computeIfAbsent(rs.getLong("build_id"), k -> new ArrayList<>())
                    .add(new BuildPartRef(rs.getString("slot"), rs.getInt("position"), rs.getString("part_id")));
        });
        return jdbc.query(BUILDS, params, (rs, n) -> new SavedBuildRow(rs.getLong("build_id"), rs.getString("name"),
                List.copyOf(parts.getOrDefault(rs.getLong("build_id"), List.of())),
                rs.getObject("created_at", OffsetDateTime.class), rs.getObject("updated_at", OffsetDateTime.class)));
    }

    @Override
    @Transactional
    public SavedBuildRow addBuild(long userId, String name, List<BuildPartRef> parts) {
        long id = jdbc.queryForObject(INSERT_BUILD, params(userId, null).addValue("name", name), Long.class);
        insertParts(id, parts);
        insertChanges(id, List.of(BuildEdit.created(name)));
        return findBuild(userId, id).orElseThrow();
    }

    @Override
    @Transactional
    public boolean updateBuild(long userId, long buildId, String name, List<BuildPartRef> parts,
                               List<BuildEdit> edits) {
        if (jdbc.update(RENAME, params(userId, buildId).addValue("name", name)) != 1) {
            return false;
        }
        jdbc.update(DELETE_PARTS, params(userId, buildId));
        insertParts(buildId, parts);
        insertChanges(buildId, edits);
        return true;
    }

    @Override
    public List<BuildChangeRow> findChanges(long userId, long buildId) {
        return jdbc.query(CHANGES, params(userId, buildId), (rs, n) -> new BuildChangeRow(rs.getLong("change_id"),
                rs.getObject("changed_at", OffsetDateTime.class),
                new BuildEdit(rs.getString("change"), rs.getString("slot"), rs.getString("old_part_id"),
                        rs.getString("new_part_id"), rs.getString("old_name"), rs.getString("new_name"))));
    }

    /** One time for every edit of a save, so they stay together (and in order) in the history. */
    private void insertChanges(long buildId, List<BuildEdit> edits) {
        OffsetDateTime now = Clocks.now();
        for (BuildEdit e : edits) {
            jdbc.update(INSERT_CHANGE, new MapSqlParameterSource("buildId", buildId).addValue("changedAt", now)
                    .addValue("change", e.change())
                    .addValue("slot", e.slot()).addValue("oldPartId", e.oldPartId())
                    .addValue("newPartId", e.newPartId()).addValue("oldName", e.oldName())
                    .addValue("newName", e.newName()));
        }
    }

    @Override
    public boolean removeBuild(long userId, long buildId) {
        return jdbc.update(DELETE_BUILD, params(userId, buildId)) == 1;   // its parts go with it (ON DELETE CASCADE)
    }

    private void insertParts(long buildId, List<BuildPartRef> parts) {
        for (BuildPartRef part : parts) {
            jdbc.update(INSERT_PART, new MapSqlParameterSource("buildId", buildId).addValue("slot", part.slot())
                    .addValue("position", part.position()).addValue("partId", part.partId()));
        }
    }

    @Override
    public int deleteAllForUser(long userId) {
        // their parts and change history go with them (ON DELETE CASCADE)
        return jdbc.update("DELETE FROM app.saved_build WHERE user_id = :userId", params(userId, null));
    }
}
