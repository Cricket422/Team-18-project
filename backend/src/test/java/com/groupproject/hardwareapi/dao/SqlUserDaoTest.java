package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the shared account checks against the real SQL in PostgreSQL 16 (Docker), using the group's app schema
 * (02_app_schema.sql). Each test starts with no accounts. Skipped without Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@IntegrationTest
class SqlUserDaoTest extends UserDaoContractTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static SqlUserDao dao;

    @BeforeAll
    static void setUp() {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/01_catalogue_schema.sql")).execute(dataSource);
        // the app schema has functions with ';' inside them, so run the file as one statement
        var appSchema = new ResourceDatabasePopulator(new ClassPathResource("db/02_app_schema.sql"));
        appSchema.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
        appSchema.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        dao = new SqlUserDao(new NamedParameterJdbcTemplate(dataSource));
    }

    @BeforeEach
    void emptyTables() {
        jdbc.execute("TRUNCATE app.user_account RESTART IDENTITY CASCADE");
    }

    @Override
    protected UserDao dao() {
        return dao;
    }

    @Test
    void erase_alsoDeletesOneTimeTokens_andTheDatabaseKeepsDeletedAccountsClosed() {
        long sam = dao.create("sam@example.com", "h", "Sam").userId();
        jdbc.update("INSERT INTO app.auth_token (user_id, purpose, token_hash, expires_at) "
                + "VALUES (?, 'reset_password', 'abc', now() + interval '1 hour')", sam);

        dao.erase(sam, java.time.OffsetDateTime.now());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.auth_token WHERE user_id = ?", Integer.class, sam))
                .isZero();
        assertThatThrownBy(() -> jdbc.update("UPDATE app.user_account SET is_active = true WHERE user_id = ?", sam))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
