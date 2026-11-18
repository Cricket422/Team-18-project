package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.SavedAppRow;
import com.groupproject.hardwareapi.model.SavedComputerRow;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * PostgreSQL implementation of {@link SavedItemsDao}. Every statement filters on user_id, so a user can't reach
 * another user's rows even with a guessed ID. Changes to the primary computer run in one transaction, because the
 * database allows only one primary per user (ux_user_primary_computer) and checks that after each statement.
 */
@Repository
@Profile("!in-memory")
public class SqlSavedItemsDao implements SavedItemsDao {

    private static final String COMPUTER_COLUMNS =
            "user_computer_id, computer_id, nickname, ram_gb, storage_gb, is_primary, added_at";

    private static final String COMPUTERS = """
            SELECT %s FROM app.user_computer
            WHERE user_id = :userId
            ORDER BY is_primary DESC, added_at, user_computer_id
            """.formatted(COMPUTER_COLUMNS);

    private static final String ONE_COMPUTER = """
            SELECT %s FROM app.user_computer WHERE user_id = :userId AND user_computer_id = :id
            """.formatted(COMPUTER_COLUMNS);

    private static final String CLEAR_PRIMARY =
            "UPDATE app.user_computer SET is_primary = false WHERE user_id = :userId AND is_primary";

    private static final String INSERT_COMPUTER = """
            INSERT INTO app.user_computer (user_id, computer_id, nickname, ram_gb, storage_gb, is_primary)
            VALUES (:userId, :computerId, :nickname, :ramGb, :storageGb, :primary)
            RETURNING %s
            """.formatted(COMPUTER_COLUMNS);

    private static final String UPDATE_COMPUTER = """
            UPDATE app.user_computer SET nickname = :nickname, ram_gb = :ramGb, storage_gb = :storageGb
            WHERE user_id = :userId AND user_computer_id = :id
            """;

    private static final String SET_PRIMARY = """
            UPDATE app.user_computer SET is_primary = true WHERE user_id = :userId AND user_computer_id = :id
            """;

    private static final String DELETE_COMPUTER = """
            DELETE FROM app.user_computer WHERE user_id = :userId AND user_computer_id = :id RETURNING is_primary
            """;

    private static final String PROMOTE_OLDEST = """
            UPDATE app.user_computer SET is_primary = true
            WHERE user_computer_id = (SELECT user_computer_id FROM app.user_computer WHERE user_id = :userId
                                      ORDER BY added_at, user_computer_id LIMIT 1)
            """;

    private static final String APPS =
            "SELECT app_id, added_at FROM app.user_app WHERE user_id = :userId ORDER BY added_at, app_id";

    private static final String INSERT_APP =
            "INSERT INTO app.user_app (user_id, app_id) VALUES (:userId, :appId) ON CONFLICT DO NOTHING";

    private static final String DELETE_APP =
            "DELETE FROM app.user_app WHERE user_id = :userId AND app_id = :appId";

    private static final RowMapper<SavedComputerRow> COMPUTER = (rs, n) -> new SavedComputerRow(
            rs.getLong("user_computer_id"), rs.getString("computer_id"), rs.getString("nickname"),
            rs.getBigDecimal("ram_gb"), rs.getBigDecimal("storage_gb"), rs.getBoolean("is_primary"),
            rs.getObject("added_at", OffsetDateTime.class));

    private static final RowMapper<SavedAppRow> APP = (rs, n) -> new SavedAppRow(
            rs.getInt("app_id"), rs.getObject("added_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlSavedItemsDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource user(long userId) {
        return new MapSqlParameterSource("userId", userId);
    }

    @Override
    public List<SavedComputerRow> findComputers(long userId) {
        return jdbc.query(COMPUTERS, user(userId), COMPUTER);
    }

    @Override
    public Optional<SavedComputerRow> findComputer(long userId, long userComputerId) {
        return jdbc.query(ONE_COMPUTER, user(userId).addValue("id", userComputerId), COMPUTER).stream().findFirst();
    }

    @Override
    @Transactional
    public SavedComputerRow addComputer(long userId, String computerId, String nickname, BigDecimal ramGb,
                                        BigDecimal storageGb, boolean primary) {
        if (primary) {
            jdbc.update(CLEAR_PRIMARY, user(userId));
        }
        var params = user(userId)
                .addValue("computerId", computerId)
                .addValue("nickname", nickname)
                .addValue("ramGb", ramGb)
                .addValue("storageGb", storageGb)
                .addValue("primary", primary);
        return jdbc.queryForObject(INSERT_COMPUTER, params, COMPUTER);
    }

    @Override
    public boolean updateComputer(long userId, long userComputerId, String nickname, BigDecimal ramGb,
                                  BigDecimal storageGb) {
        var params = user(userId)
                .addValue("id", userComputerId)
                .addValue("nickname", nickname)
                .addValue("ramGb", ramGb)
                .addValue("storageGb", storageGb);
        return jdbc.update(UPDATE_COMPUTER, params) == 1;
    }

    @Override
    @Transactional
    public boolean makePrimary(long userId, long userComputerId) {
        if (findComputer(userId, userComputerId).isEmpty()) {
            return false;
        }
        jdbc.update(CLEAR_PRIMARY, user(userId));
        return jdbc.update(SET_PRIMARY, user(userId).addValue("id", userComputerId)) == 1;
    }

    @Override
    @Transactional
    public boolean removeComputer(long userId, long userComputerId) {
        List<Boolean> wasPrimary = jdbc.queryForList(DELETE_COMPUTER, user(userId).addValue("id", userComputerId),
                Boolean.class);
        if (wasPrimary.isEmpty()) {
            return false;
        }
        if (wasPrimary.get(0)) {
            jdbc.update(PROMOTE_OLDEST, user(userId));
        }
        return true;
    }

    @Override
    public List<SavedAppRow> findApps(long userId) {
        return jdbc.query(APPS, user(userId), APP);
    }

    @Override
    public boolean addApp(long userId, int appId) {
        return jdbc.update(INSERT_APP, user(userId).addValue("appId", appId)) == 1;
    }

    @Override
    public boolean removeApp(long userId, int appId) {
        return jdbc.update(DELETE_APP, user(userId).addValue("appId", appId)) == 1;
    }

    @Override
    public int deleteAllForUser(long userId) {
        return jdbc.update("DELETE FROM app.user_computer WHERE user_id = :userId", user(userId))
                + jdbc.update("DELETE FROM app.user_app WHERE user_id = :userId", user(userId));
    }
}
