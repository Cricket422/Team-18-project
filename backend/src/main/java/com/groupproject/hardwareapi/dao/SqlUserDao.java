package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

/** PostgreSQL implementation of {@link UserDao}. Active unless the "in-memory" profile is on. */
@Repository
@Profile("!in-memory")
public class SqlUserDao implements UserDao {

    private static final String COLUMNS =
            "user_id, email, password_hash, display_name, role, is_active, created_at, last_login_at";

    private static final String BY_EMAIL =
            "SELECT " + COLUMNS + " FROM app.user_account WHERE lower(email) = lower(:email)";

    private static final String BY_ID =
            "SELECT " + COLUMNS + " FROM app.user_account WHERE user_id = :id";

    // the unique index on lower(email) rejects duplicates, whatever their case
    private static final String INSERT = """
            INSERT INTO app.user_account (email, password_hash, display_name)
            VALUES (:email, :hash, :name)
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String RECORD_LOGIN =
            "UPDATE app.user_account SET last_login_at = now() WHERE user_id = :id";

    private static final String UPDATE_NAME =
            "UPDATE app.user_account SET display_name = :name WHERE user_id = :id";

    private static final String UPDATE_PASSWORD =
            "UPDATE app.user_account SET password_hash = :hash WHERE user_id = :id";

    private static final String DEACTIVATE =
            "UPDATE app.user_account SET is_active = false WHERE user_id = :id";

    private static final RowMapper<UserAccount> USER = (rs, n) -> new UserAccount(
            rs.getLong("user_id"),
            rs.getString("email"),
            rs.getString("password_hash"),
            rs.getString("display_name"),
            rs.getString("role"),
            rs.getBoolean("is_active"),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("last_login_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlUserDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        return jdbc.query(BY_EMAIL, new MapSqlParameterSource("email", email), USER).stream().findFirst();
    }

    @Override
    public Optional<UserAccount> findById(long userId) {
        return jdbc.query(BY_ID, new MapSqlParameterSource("id", userId), USER).stream().findFirst();
    }

    @Override
    public UserAccount create(String email, String passwordHash, String displayName) {
        var params = new MapSqlParameterSource()
                .addValue("email", email)
                .addValue("hash", passwordHash)
                .addValue("name", displayName);
        try {
            return jdbc.queryForObject(INSERT, params, USER);
        } catch (DuplicateKeyException e) {
            throw new EmailAlreadyUsedException(email);
        }
    }

    @Override
    public void recordLogin(long userId) {
        jdbc.update(RECORD_LOGIN, new MapSqlParameterSource("id", userId));
    }

    @Override
    public void updateDisplayName(long userId, String displayName) {
        jdbc.update(UPDATE_NAME, new MapSqlParameterSource("id", userId).addValue("name", displayName));
    }

    @Override
    public void updatePasswordHash(long userId, String passwordHash) {
        jdbc.update(UPDATE_PASSWORD, new MapSqlParameterSource("id", userId).addValue("hash", passwordHash));
    }

    @Override
    public void deactivate(long userId) {
        jdbc.update(DEACTIVATE, new MapSqlParameterSource("id", userId));
    }
}
