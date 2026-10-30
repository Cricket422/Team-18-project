package com.groupproject.hardwareapi.dao;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Copies sample-catalogue.json into a PostgreSQL database that already has the catalogue schema
 * (01_catalogue_schema.sql, which also fills verdict_type). Used by the PostgreSQL tests.
 */
final class SampleCatalogueSeeder {

    private static final List<String> TABLES_IN_FK_ORDER =
            List.of("application", "app_requirement", "part_requirement", "component", "computer", "computer_feature",
                    "compatibility", "compatibility_issue");

    private SampleCatalogueSeeder() {
    }

    static void seed(JdbcTemplate jdbc) throws IOException {
        Map<String, List<Map<String, Object>>> data;
        try (InputStream in = SampleCatalogueSeeder.class.getResourceAsStream("/sample-catalogue.json")) {
            data = new ObjectMapper().readValue(in, new TypeReference<>() { });
        }
        for (String table : TABLES_IN_FK_ORDER) {
            for (Map<String, Object> row : data.get(table)) {
                List<String> columns = new ArrayList<>(row.keySet());
                String sql = "INSERT INTO catalogue." + table + " (" + String.join(", ", columns) + ") VALUES ("
                        + String.join(", ", columns.stream().map(c -> "?").toList()) + ")";
                jdbc.update(sql, columns.stream().map(row::get).toArray());
            }
        }
    }
}
