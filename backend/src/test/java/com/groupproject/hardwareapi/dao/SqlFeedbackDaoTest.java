package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

/**
 * Runs the shared feedback checks against the real SQL in PostgreSQL 16 (Docker), with the catalogue sample (for
 * the foreign keys to computers and apps) and the app schema, including its rule that only admins write internal
 * notes. Skipped without Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@IntegrationTest
class SqlFeedbackDaoTest extends FeedbackDaoContractTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static SqlFeedbackDao dao;
    private static SqlUserDao users;

    @BeforeAll
    static void setUp() throws Exception {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/01_catalogue_schema.sql")).execute(dataSource);
        var appSchema = new ResourceDatabasePopulator(new ClassPathResource("db/02_app_schema.sql"));
        appSchema.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
        appSchema.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        SampleCatalogueSeeder.seed(jdbc);
        var named = new NamedParameterJdbcTemplate(dataSource);
        dao = new SqlFeedbackDao(named);
        users = new SqlUserDao(named);
    }

    @BeforeEach
    void emptyTables() {
        jdbc.execute("TRUNCATE app.user_account, app.feedback RESTART IDENTITY CASCADE");
    }

    @Override
    protected FeedbackDao dao() {
        return dao;
    }

    @Override
    protected long newUser() {
        return users.create("user-" + UUID.randomUUID() + "@example.com", "hash", "Test").userId();
    }

    @Override
    protected long newAdmin() {
        long id = newUser();
        jdbc.update("UPDATE app.user_account SET role = 'admin' WHERE user_id = ?", id);
        return id;
    }
}
