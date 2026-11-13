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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the shared audit-log checks against PostgreSQL 16 (Docker), and checks that the action list in the schema
 * matches. Skipped without Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@IntegrationTest
class SqlAuditDaoTest extends AuditDaoContractTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private static SqlAuditDao dao;
    private static SqlUserDao users;

    @BeforeAll
    static void setUp() {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/01_catalogue_schema.sql")).execute(dataSource);
        var appSchema = new ResourceDatabasePopulator(new ClassPathResource("db/02_app_schema.sql"));
        appSchema.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
        appSchema.execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        var named = new NamedParameterJdbcTemplate(dataSource);
        dao = new SqlAuditDao(named);
        users = new SqlUserDao(named);
    }

    @BeforeEach
    void emptyTables() {
        jdbc.execute("TRUNCATE app.user_account RESTART IDENTITY CASCADE");
    }

    @Override
    protected AuditDao dao() {
        return dao;
    }

    @Override
    protected long newUser() {
        return users.create("u-" + UUID.randomUUID() + "@example.com", "h", "T").userId();
    }

    @Override
    protected long newAdmin() {
        long id = newUser();
        users.setRole(id, "admin", null);
        return id;
    }

    @Override
    protected void eraseUser(long userId) {
        users.erase(userId, java.time.OffsetDateTime.now());
    }

    @Test
    void eraseDetails_isRefusedForAnAccountThatHasntBeenErased() {
        long admin = newAdmin();
        long sam = newUser();
        dao.record(admin, "account_edit", sam, null, "name 'Sam' -> 'Samuel'");
        assertThatThrownBy(() -> dao.eraseDetails(sam)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(dao.find(sam, null, null, 50, 0).get(0).details()).isEqualTo("name 'Sam' -> 'Samuel'");
    }

    @Test
    void unknownActions_areRefusedByTheDatabase() {
        long admin = newAdmin();
        assertThatThrownBy(() -> dao.record(admin, "delete_everything", null, null, null))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
