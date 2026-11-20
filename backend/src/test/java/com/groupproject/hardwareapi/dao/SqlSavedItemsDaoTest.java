package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the shared saved-items checks against the real SQL in PostgreSQL 16 (Docker), with the catalogue sample
 * (so the foreign keys to computers and apps hold) and the app schema. Skipped without Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@IntegrationTest
class SqlSavedItemsDaoTest extends SavedItemsDaoContractTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static SqlSavedItemsDao dao;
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
        dao = new SqlSavedItemsDao(named);
        users = new SqlUserDao(named);
    }

    @BeforeEach
    void emptyTables() {
        jdbc.execute("TRUNCATE app.user_account RESTART IDENTITY CASCADE");
    }

    // Defect D-05: the database itself allows each model once per user, so two saves at the same moment can't both land
    @Test
    void sameModelTwice_isRefusedByTheDatabase() {
        long sam = newUser();
        dao.addComputer(sam, "C063", null, null, null, true);
        assertThatThrownBy(() -> dao.addComputer(sam, "C063", null, null, null, false))
                .isInstanceOf(DuplicateKeyException.class);
        long priya = newUser();
        dao.addComputer(priya, "C063", null, null, null, true);   // another user may save the same model
        assertThat(dao.findComputers(sam)).hasSize(1);
    }

    @Override
    protected SavedItemsDao dao() {
        return dao;
    }

    @Override
    protected long newUser() {
        return users.create("user-" + UUID.randomUUID() + "@example.com", "hash", "Test").userId();
    }
}
