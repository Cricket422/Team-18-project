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
 * Runs the shared submission checks against PostgreSQL 16 (Docker), with the catalogue sample so an imported
 * submission can point at a real computer. Skipped without Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@IntegrationTest
class SqlSubmissionDaoTest extends SubmissionDaoContractTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static SqlSubmissionDao dao;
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
        dao = new SqlSubmissionDao(named);
        users = new SqlUserDao(named);
    }

    @BeforeEach
    void emptyTables() {
        jdbc.execute("TRUNCATE app.user_account, app.hardware_submission RESTART IDENTITY CASCADE");
    }

    @Override
    protected SubmissionDao dao() {
        return dao;
    }

    @Override
    protected long newAdmin() {
        long id = users.create("a-" + UUID.randomUUID() + "@example.com", "h", "Admin").userId();
        users.setRole(id, "admin", null);
        return id;
    }
}
