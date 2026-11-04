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
 * Copies sample-catalogue.json and sample-pc-parts.json into a PostgreSQL database that already has the catalogue
 * schema (01_catalogue_schema.sql, which also fills verdict_type). Used by the PostgreSQL tests.
 */
final class SampleCatalogueSeeder {

    private static final List<String> TABLES_IN_FK_ORDER =
            List.of("application", "app_requirement", "part_requirement", "component", "computer", "computer_feature",
                    "compatibility", "compatibility_issue");

    private static final List<String> PART_TABLES_IN_FK_ORDER =
            List.of("part", "part_cpu", "part_motherboard", "part_ram", "part_gpu", "part_psu", "part_case",
                    "part_cooler", "part_storage", "case_board_size", "case_psu_size", "cooler_socket");

    private SampleCatalogueSeeder() {
    }

    static void seed(JdbcTemplate jdbc) throws IOException {
        Map<String, List<Map<String, Object>>> data;
        try (InputStream in = SampleCatalogueSeeder.class.getResourceAsStream("/sample-catalogue.json")) {
            data = new ObjectMapper().readValue(in, new TypeReference<>() { });
        }
        for (String table : TABLES_IN_FK_ORDER) {
            insert(jdbc, table, data.get(table));
        }
        Map<String, Object> parts;
        try (InputStream in = SampleCatalogueSeeder.class.getResourceAsStream("/sample-pc-parts.json")) {
            parts = new ObjectMapper().readValue(in, new TypeReference<>() { });
        }
        for (Object socket : (List<?>) parts.get("socket")) {
            jdbc.update("INSERT INTO catalogue.socket VALUES (?)", socket);
        }
        for (Object size : (List<?>) parts.get("board_size")) {
            jdbc.update("INSERT INTO catalogue.board_size VALUES (?)", size);
        }
        for (String table : PART_TABLES_IN_FK_ORDER) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> rows = (List<Map<String, Object>>) parts.get(table);
            insert(jdbc, table, rows);
        }
    }

    private static void insert(JdbcTemplate jdbc, String table, List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            List<String> columns = new ArrayList<>(row.keySet());
            String sql = "INSERT INTO catalogue." + table + " (" + String.join(", ", columns) + ") VALUES ("
                    + String.join(", ", columns.stream().map(c -> c.equals("part_id") ? "CAST(? AS uuid)" : "?").toList())
                    + ")";
            jdbc.update(sql, columns.stream().map(row::get).toArray());
        }
    }
}
