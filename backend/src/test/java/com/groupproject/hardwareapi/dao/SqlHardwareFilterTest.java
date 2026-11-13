package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs the hardware filter checks against the real SQL in PostgreSQL 16 (Docker). Skipped without Docker. */
@Testcontainers(disabledWithoutDocker = true)
@IntegrationTest
class SqlHardwareFilterTest extends HardwareFilterContractTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static SqlCatalogueDao dao;

    @BeforeAll
    static void setUp() throws Exception {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/01_catalogue_schema.sql")).execute(dataSource);
        SampleCatalogueSeeder.seed(new JdbcTemplate(dataSource));
        dao = new SqlCatalogueDao(new NamedParameterJdbcTemplate(dataSource));
    }

    @Override
    protected CatalogueDao dao() {
        return dao;
    }
}
