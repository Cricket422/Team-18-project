package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.model.UserFilter;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** PostgreSQL implementation of {@link UserDao}. Active unless the "in-memory" profile is on. */
@Repository
@Profile("!in-memory")
public class SqlUserDao implements UserDao {

    private static final String COLUMNS = """
            user_id, email, password_hash, display_name, role, is_active, created_at, last_login_at,
            must_change_password, sessions_valid_from, erased_at, deactivated_by_user""";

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

    private static final String UPDATE_PASSWORD = """
            UPDATE app.user_account
            SET password_hash = :hash, must_change_password = :mustChange, sessions_valid_from = :validFrom
            WHERE user_id = :id
            """;

    private static final String DEACTIVATE = """
            UPDATE app.user_account SET is_active = false, deactivated_by_user = true, sessions_valid_from = :validFrom
            WHERE user_id = :id
            """;

    private static final String REACTIVATE_SELF = """
            UPDATE app.user_account SET is_active = true, deactivated_by_user = false
            WHERE user_id = :id AND deactivated_by_user
            """;

    private static final String ERASE = """
            UPDATE app.user_account
            SET email = :email, password_hash = :hash, display_name = :name, role = 'user', is_active = false,
                email_verified_at = NULL, last_login_at = NULL, must_change_password = false,
                sessions_valid_from = :at, erased_at = :at, deactivated_by_user = false
            WHERE user_id = :id
            """;

    private static final String DELETE_TOKENS = "DELETE FROM app.auth_token WHERE user_id = :id";

    // Search text is matched anywhere in the email or name; % and _ in it are matched literally.
    private static final String FILTER = """
            WHERE (CAST(:pattern AS text) IS NULL
                   OR lower(email) LIKE :pattern ESCAPE '\\' OR lower(display_name) LIKE :pattern ESCAPE '\\')
              AND (CAST(:role AS text) IS NULL OR role = :role)
              AND (CAST(:active AS boolean) IS NULL OR is_active = :active)
            """;

    private static final String SEARCH = "SELECT " + COLUMNS + " FROM app.user_account " + FILTER
            + " ORDER BY user_id LIMIT :limit OFFSET :offset";

    private static final String COUNT = "SELECT count(*) FROM app.user_account " + FILTER;

    private static final String COUNT_ADMINS =
            "SELECT count(*) FROM app.user_account WHERE role = 'admin' AND is_active";

    private static final String SET_ACTIVE =
            """
            UPDATE app.user_account SET is_active = :active, deactivated_by_user = false, sessions_valid_from = :validFrom
            WHERE user_id = :id
            """;

    private static final String SET_ROLE =
            "UPDATE app.user_account SET role = :role, sessions_valid_from = :validFrom WHERE user_id = :id";

    private static final String UPDATE_EMAIL = """
            UPDATE app.user_account SET email = :email, email_verified_at = NULL, sessions_valid_from = :validFrom
            WHERE user_id = :id
            """;

    private static final RowMapper<UserAccount> USER = (rs, n) -> new UserAccount(
            rs.getLong("user_id"),
            rs.getString("email"),
            rs.getString("password_hash"),
            rs.getString("display_name"),
            rs.getString("role"),
            rs.getBoolean("is_active"),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("last_login_at", OffsetDateTime.class),
            rs.getBoolean("must_change_password"),
            rs.getObject("sessions_valid_from", OffsetDateTime.class),
            rs.getObject("erased_at", OffsetDateTime.class),
            rs.getBoolean("deactivated_by_user"));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlUserDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource id(long userId) {
        return new MapSqlParameterSource("id", userId);
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        return jdbc.query(BY_EMAIL, new MapSqlParameterSource("email", email), USER).stream().findFirst();
    }

    @Override
    public Optional<UserAccount> findById(long userId) {
        return jdbc.query(BY_ID, id(userId), USER).stream().findFirst();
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
        jdbc.update(RECORD_LOGIN, id(userId));
    }

    @Override
    public void updateDisplayName(long userId, String displayName) {
        jdbc.update(UPDATE_NAME, id(userId).addValue("name", displayName));
    }

    @Override
    public void updatePasswordHash(long userId, String passwordHash, boolean mustChangePassword,
                                   OffsetDateTime sessionsValidFrom) {
        jdbc.update(UPDATE_PASSWORD, id(userId).addValue("hash", passwordHash)
                .addValue("mustChange", mustChangePassword).addValue("validFrom", sessionsValidFrom));
    }

    @Override
    public void deactivate(long userId, OffsetDateTime sessionsValidFrom) {
        jdbc.update(DEACTIVATE, id(userId).addValue("validFrom", sessionsValidFrom));
    }

    @Override
    public boolean reactivateSelf(long userId) {
        return jdbc.update(REACTIVATE_SELF, id(userId)) == 1;
    }

    @Override
    public void erase(long userId, OffsetDateTime at) {
        jdbc.update(ERASE, id(userId).addValue("email", UserAccount.erasedEmail(userId))
                .addValue("hash", UserAccount.ERASED_PASSWORD_HASH).addValue("name", UserAccount.ERASED_NAME)
                .addValue("at", at));
        jdbc.update(DELETE_TOKENS, id(userId));
    }

    private static MapSqlParameterSource filterParams(UserFilter f) {
        String pattern = f.query() == null || f.query().isBlank() ? null
                : "%" + f.query().trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return new MapSqlParameterSource()
                .addValue("pattern", pattern)
                .addValue("role", f.role())
                .addValue("active", f.active())
                .addValue("limit", f.limit())
                .addValue("offset", f.offset());
    }

    @Override
    public List<UserAccount> search(UserFilter filter) {
        return jdbc.query(SEARCH, filterParams(filter), USER);
    }

    @Override
    public int count(UserFilter filter) {
        Integer n = jdbc.queryForObject(COUNT, filterParams(filter), Integer.class);
        return n == null ? 0 : n;
    }

    @Override
    public int countActiveAdmins() {
        Integer n = jdbc.queryForObject(COUNT_ADMINS, new MapSqlParameterSource(), Integer.class);
        return n == null ? 0 : n;
    }

    @Override
    public void setActive(long userId, boolean active, OffsetDateTime sessionsValidFrom) {
        jdbc.update(SET_ACTIVE, id(userId).addValue("active", active).addValue("validFrom", sessionsValidFrom));
    }

    @Override
    public void setRole(long userId, String role, OffsetDateTime sessionsValidFrom) {
        jdbc.update(SET_ROLE, id(userId).addValue("role", role).addValue("validFrom", sessionsValidFrom));
    }

    @Override
    public void updateEmail(long userId, String email, OffsetDateTime sessionsValidFrom) {
        try {
            jdbc.update(UPDATE_EMAIL, id(userId).addValue("email", email).addValue("validFrom", sessionsValidFrom));
        } catch (DuplicateKeyException e) {
            throw new EmailAlreadyUsedException(email);
        }
    }
}
