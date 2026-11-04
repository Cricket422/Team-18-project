package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.ComputerParts;
import com.groupproject.hardwareapi.model.PartRequirement;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlTypeValue;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** PostgreSQL implementation of {@link ComponentDao}. Active unless the "in-memory" profile is on. */
@Repository
@Profile("!in-memory")
public class SqlComponentDao implements ComponentDao {

    private static final String COMPONENT_COLUMNS =
            "component_id, component_type, name, brand, segment, score, cores, threads, vram_gb, integrated_gpu";

    private static final String SEARCH = """
            SELECT %s
            FROM catalogue.component
            WHERE is_active
              AND (CAST(:type AS text) IS NULL OR component_type = :type)
              AND NOT EXISTS (
                    SELECT 1 FROM unnest(CAST(:words AS text[])) AS w(word)
                    WHERE position(w.word IN lower(name || ' ' || match_key || ' ' || coalesce(aliases, ''))) = 0)
            ORDER BY (match_key = :phrase OR lower(name) = :phrase) DESC, length(name), score DESC, component_id
            LIMIT :limit
            """.formatted(COMPONENT_COLUMNS);

    private static final String LIST = """
            SELECT %s
            FROM catalogue.component
            WHERE is_active AND (CAST(:type AS text) IS NULL OR component_type = :type)
            ORDER BY component_type, brand COLLATE "C", name COLLATE "C", component_id
            """.formatted(COMPONENT_COLUMNS);

    private static final String BY_ID = """
            SELECT %s FROM catalogue.component WHERE component_id = :id
            """.formatted(COMPONENT_COLUMNS);

    private static final String PART_REQUIREMENTS = """
            SELECT a.app_name, a.category, r.os, r.availability, r.min_cpu, r.rec_cpu, r.min_gpu, r.rec_gpu,
                   p.min_cpu_score, p.rec_cpu_score, p.min_cpu_cores, p.min_cpu_ghz,
                   p.requires_avx2, p.requires_sse42, p.requires_virtualisation,
                   p.requires_apple_silicon, p.rec_requires_apple_silicon,
                   p.min_gpu_score, p.rec_gpu_score, r.min_vram_gb, r.rec_vram_gb,
                   p.min_vram_shared_ok, p.rec_vram_shared_ok, p.min_directx, p.min_opengl,
                   p.requires_vulkan_1_3, p.requires_metal, p.requires_certified_gpu,
                   r.min_ram_gb, r.rec_ram_gb, r.min_storage_gb, r.rec_storage_gb
            FROM catalogue.app_requirement r
            JOIN catalogue.application a ON a.app_id = r.app_id AND a.is_active
            LEFT JOIN catalogue.part_requirement p ON p.app_id = r.app_id AND p.os = r.os
            WHERE r.os = :os AND (cardinality(CAST(:apps AS text[])) = 0 OR a.app_name = ANY (CAST(:apps AS text[])))
            ORDER BY a.category, a.app_name
            """;

    private static final String COMPUTER_PARTS = """
            SELECT computer_id, brand, model, form_factor, os, cpu_name, cpu_cores, cpu_mark,
                   gpu_name, gpu_type, vram_gb, g3d_mark, cpu_upgrade, gpu_upgrade
            FROM catalogue.computer
            WHERE computer_id = :id
            """;

    private static final String UPGRADE_CANDIDATES = """
            SELECT %s
            FROM catalogue.component
            WHERE is_active
              AND component_type = :type
              AND segment = ANY (CAST(:segments AS text[]))
              AND score >= :minScore
              AND (CAST(:minVram AS numeric) IS NULL OR vram_gb >= :minVram)
              AND (CAST(:brand AS text) IS NULL OR brand = :brand)
            ORDER BY score, name
            """.formatted(COMPONENT_COLUMNS);

    private static final RowMapper<ComponentSummary> COMPONENT = (rs, i) -> new ComponentSummary(
            rs.getString("component_id"), rs.getString("component_type"), rs.getString("name"), rs.getString("brand"),
            rs.getString("segment"), rs.getInt("score"), rs.getObject("cores", Integer.class),
            rs.getObject("threads", Integer.class), rs.getBigDecimal("vram_gb"), rs.getString("integrated_gpu"));

    private static final RowMapper<PartRequirement> REQUIREMENT = (rs, i) -> new PartRequirement(
            rs.getString("app_name"), rs.getString("category"), rs.getString("os"), rs.getString("availability"),
            rs.getString("min_cpu"), rs.getString("rec_cpu"), rs.getString("min_gpu"), rs.getString("rec_gpu"),
            integer(rs, "min_cpu_score"), integer(rs, "rec_cpu_score"), integer(rs, "min_cpu_cores"),
            rs.getBigDecimal("min_cpu_ghz"),
            bool(rs, "requires_avx2"), bool(rs, "requires_sse42"), bool(rs, "requires_virtualisation"),
            bool(rs, "requires_apple_silicon"), bool(rs, "rec_requires_apple_silicon"),
            integer(rs, "min_gpu_score"), integer(rs, "rec_gpu_score"),
            rs.getBigDecimal("min_vram_gb"), rs.getBigDecimal("rec_vram_gb"),
            bool(rs, "min_vram_shared_ok"), bool(rs, "rec_vram_shared_ok"),
            rs.getBigDecimal("min_directx"), rs.getBigDecimal("min_opengl"),
            bool(rs, "requires_vulkan_1_3"), bool(rs, "requires_metal"), bool(rs, "requires_certified_gpu"),
            rs.getBigDecimal("min_ram_gb"), rs.getBigDecimal("rec_ram_gb"),
            rs.getBigDecimal("min_storage_gb"), rs.getBigDecimal("rec_storage_gb"));

    private static final RowMapper<ComputerParts> COMPUTER = (rs, i) -> new ComputerParts(
            rs.getString("computer_id"), rs.getString("brand"), rs.getString("model"), rs.getString("form_factor"),
            rs.getString("os"), rs.getString("cpu_name"), integer(rs, "cpu_cores"), integer(rs, "cpu_mark"),
            rs.getString("gpu_name"), rs.getString("gpu_type"), rs.getBigDecimal("vram_gb"), integer(rs, "g3d_mark"),
            rs.getString("cpu_upgrade"), rs.getString("gpu_upgrade"));

    private final NamedParameterJdbcTemplate jdbc;

    public SqlComponentDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ComponentSummary> searchComponents(String type, List<String> words, int limit) {
        var params = new MapSqlParameterSource()
                .addValue("type", type, Types.VARCHAR)
                .addValue("words", textArray(words))
                .addValue("phrase", String.join(" ", words))
                .addValue("limit", limit);
        return jdbc.query(SEARCH, params, COMPONENT);
    }

    @Override
    public List<ComponentSummary> listComponents(String type) {
        var params = new MapSqlParameterSource().addValue("type", type, Types.VARCHAR);
        return jdbc.query(LIST, params, COMPONENT);
    }

    @Override
    public Optional<ComponentSummary> findComponent(String componentId) {
        var params = new MapSqlParameterSource().addValue("id", componentId);
        return jdbc.query(BY_ID, params, COMPONENT).stream().findFirst();
    }

    @Override
    public List<PartRequirement> findPartRequirements(String os, List<String> appNames) {
        var params = new MapSqlParameterSource()
                .addValue("os", os)
                .addValue("apps", textArray(appNames));
        return jdbc.query(PART_REQUIREMENTS, params, REQUIREMENT);
    }

    @Override
    public Optional<ComputerParts> findComputerParts(String computerId) {
        var params = new MapSqlParameterSource().addValue("id", computerId);
        return jdbc.query(COMPUTER_PARTS, params, COMPUTER).stream().findFirst();
    }

    @Override
    public List<ComponentSummary> findUpgradeCandidates(String type, List<String> segments, int minScore,
                                                        BigDecimal minVramGb, String brand) {
        var params = new MapSqlParameterSource()
                .addValue("type", type)
                .addValue("segments", textArray(segments))
                .addValue("minScore", minScore)
                .addValue("minVram", minVramGb, Types.NUMERIC)
                .addValue("brand", brand, Types.VARCHAR);
        return jdbc.query(UPGRADE_CANDIDATES, params, COMPONENT);
    }

    // Nullable column helpers: getInt/getBoolean would turn NULL into 0/false, which means something different here
    private static Integer integer(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, Integer.class);
    }

    private static Boolean bool(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, Boolean.class);
    }

    /** Sends a Java list as a PostgreSQL text[] (same approach as SqlCatalogueDao). */
    private static SqlTypeValue textArray(Collection<String> values) {
        Object[] elements = values.toArray();
        return (ps, paramIndex, sqlType, typeName) ->
                ps.setArray(paramIndex, ps.getConnection().createArrayOf("text", elements));
    }
}
