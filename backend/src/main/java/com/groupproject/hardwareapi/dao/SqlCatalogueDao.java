package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlTypeValue;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * PostgreSQL implementation. The SQL is the group's 05_queries.sql, adapted for JDBC:
 * <ul>
 *   <li>named parameters ({@code :apps}) instead of psql variables ({@code :'apps'});</li>
 *   <li>list inputs are sent as real {@code text[]} arrays (see {@code textArray});</li>
 *   <li>"no filter" is an empty list rather than NULL, and LIMIT is a parameter;</li>
 *   <li>an extra sort column (computer_id) so ties always come back in the same order.</li>
 * </ul>
 * Active unless the "in-memory" profile is on.
 */
@Repository
@Profile("!in-memory")
public class SqlCatalogueDao implements CatalogueDao {

    // ---------------------------------------------------------------- SQL

    private static final String Q1_COMPUTERS_FOR_APPS = """
            SELECT c.computer_id, c.brand, c.model, c.year, c.form_factor, c.os,
                   count(*) FILTER (WHERE x.verdict = 'Meets recommended') AS apps_at_recommended
            FROM catalogue.computer c
            JOIN catalogue.compatibility x ON x.computer_id = c.computer_id AND x.is_native_os
            JOIN catalogue.verdict_type v  ON v.verdict = x.verdict
            JOIN catalogue.application a   ON a.app_id = x.app_id
            WHERE c.is_active AND a.app_name = ANY (:apps)
            GROUP BY c.computer_id
            HAVING bool_and(v.runs) AND count(*) = cardinality(:apps)
            ORDER BY apps_at_recommended DESC, c.year DESC, c.computer_id
            LIMIT :limit
            """;

    private static final String Q4_FIND_COMPUTERS = """
            SELECT computer_id, brand, model, year, form_factor, os, ram_gb, ram_upgrade
            FROM catalogue.computer
            WHERE is_active
              AND (cardinality(:brands) = 0       OR brand       = ANY (:brands))
              AND (cardinality(:oses) = 0         OR os          = ANY (:oses))
              AND (cardinality(:formFactors) = 0  OR form_factor = ANY (:formFactors))
              AND (CAST(:minRamGb AS numeric) IS NULL OR ram_gb >= :minRamGb)
            ORDER BY year DESC, brand, computer_id
            LIMIT :limit
            """;

    private static final String Q2_APPS_FOR_COMPUTER = """
            SELECT a.app_name, a.category, x.os, x.verdict, x.caveats
            FROM catalogue.compatibility x
            JOIN catalogue.application a  ON a.app_id = x.app_id AND a.is_active
            JOIN catalogue.verdict_type v ON v.verdict = x.verdict
            WHERE x.computer_id = :computerId AND v.runs AND (x.is_native_os OR :includeLinux)
            ORDER BY x.is_native_os DESC, v.sort_rank, a.category, a.app_name
            LIMIT :limit
            """;

    private static final String Q3_FAILING_COMPONENTS = """
            SELECT x.verdict, x.detail, x.upgrade_path,
                   i.issue_type, i.component, i.problem, i.required, i.computer_has,
                   i.upgrade_possible, i.upgrade_note
            FROM catalogue.compatibility x
            JOIN catalogue.computer c    ON c.computer_id = x.computer_id AND c.os = x.os
            JOIN catalogue.application a ON a.app_id = x.app_id
            LEFT JOIN catalogue.compatibility_issue i
                   ON (i.computer_id, i.app_id, i.os) = (x.computer_id, x.app_id, x.os)
            WHERE x.computer_id = :computerId AND a.app_name = :appName
            ORDER BY i.issue_no
            """;

    private static final String ACTIVE_APPLICATIONS = """
            SELECT app_id, app_name, category
            FROM catalogue.application
            WHERE is_active AND (CAST(:category AS text) IS NULL OR category = :category)
            ORDER BY category, app_name
            """;

    private static final String ACTIVE_APP_NAMES = """
            SELECT app_name FROM catalogue.application WHERE is_active AND app_name = ANY (:names)
            """;

    private static final String ONE_COMPUTER = """
            SELECT computer_id, brand, model, year, form_factor, os, ram_gb, ram_upgrade
            FROM catalogue.computer
            WHERE computer_id = :computerId
            """;

    private static final String COMPUTER_EXISTS = """
            SELECT EXISTS (SELECT 1 FROM catalogue.computer WHERE computer_id = :computerId)
            """;

    // ---------------------------------------------------------------- row mappers

    private static final RowMapper<ComputerRecommendation> RECOMMENDATION = (rs, i) -> new ComputerRecommendation(
            rs.getString("computer_id"), rs.getString("brand"), rs.getString("model"), rs.getInt("year"),
            rs.getString("form_factor"), rs.getString("os"), rs.getInt("apps_at_recommended"));

    private static final RowMapper<ComputerSummary> SUMMARY = (rs, i) -> new ComputerSummary(
            rs.getString("computer_id"), rs.getString("brand"), rs.getString("model"), rs.getInt("year"),
            rs.getString("form_factor"), rs.getString("os"), rs.getBigDecimal("ram_gb"), rs.getString("ram_upgrade"));

    private static final RowMapper<AppOnComputer> APP_ON_COMPUTER = (rs, i) -> new AppOnComputer(
            rs.getString("app_name"), rs.getString("category"), rs.getString("os"),
            rs.getString("verdict"), rs.getString("caveats"));

    private static final RowMapper<ApplicationSummary> APPLICATION = (rs, i) -> new ApplicationSummary(
            rs.getInt("app_id"), rs.getString("app_name"), rs.getString("category"));

    // ---------------------------------------------------------------- implementation

    private final NamedParameterJdbcTemplate jdbc;

    /** Spring Boot creates the NamedParameterJdbcTemplate from the datasource settings and injects it here. */
    public SqlCatalogueDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ComputerRecommendation> findComputersRunningAll(List<String> appNames, int limit) {
        var params = new MapSqlParameterSource()
                .addValue("apps", textArray(appNames))
                .addValue("limit", limit);
        return jdbc.query(Q1_COMPUTERS_FOR_APPS, params, RECOMMENDATION);
    }

    @Override
    public List<ComputerSummary> searchComputers(HardwareSearchRequest criteria, int limit) {
        var params = new MapSqlParameterSource()
                .addValue("brands", textArray(criteria.brands()))
                .addValue("oses", textArray(criteria.oses()))
                .addValue("formFactors", textArray(criteria.formFactors()))
                .addValue("minRamGb", criteria.minRamGb(), Types.NUMERIC)
                .addValue("limit", limit);
        return jdbc.query(Q4_FIND_COMPUTERS, params, SUMMARY);
    }

    @Override
    public List<AppOnComputer> findAppsRunningOn(String computerId, boolean includeLinux, int limit) {
        var params = new MapSqlParameterSource()
                .addValue("computerId", computerId)
                .addValue("includeLinux", includeLinux)
                .addValue("limit", limit);
        return jdbc.query(Q2_APPS_FOR_COMPUTER, params, APP_ON_COMPUTER);
    }

    @Override
    public Optional<CompatibilityResult> findCompatibility(String computerId, String appName) {
        var params = new MapSqlParameterSource()
                .addValue("computerId", computerId)
                .addValue("appName", appName);
        // Q3 returns one row per failing component (or one row with null issue columns when nothing fails),
        // so read all rows and fold them into a single result.
        ResultSetExtractor<Optional<CompatibilityResult>> foldRows = rs -> {
            if (!rs.next()) {
                return Optional.empty();
            }
            String verdict = rs.getString("verdict");
            String detail = rs.getString("detail");
            String upgradePath = rs.getString("upgrade_path");
            List<CompatibilityIssue> issues = new ArrayList<>();
            do {
                if (rs.getString("component") != null) {
                    issues.add(new CompatibilityIssue(
                            rs.getString("issue_type"), rs.getString("component"), rs.getString("problem"),
                            rs.getString("required"), rs.getString("computer_has"),
                            rs.getString("upgrade_possible"), rs.getString("upgrade_note")));
                }
            } while (rs.next());
            return Optional.of(new CompatibilityResult(computerId, appName, verdict, detail, upgradePath, issues));
        };
        return jdbc.query(Q3_FAILING_COMPONENTS, params, foldRows);
    }

    @Override
    public List<ApplicationSummary> findActiveApplications(String category) {
        var params = new MapSqlParameterSource().addValue("category", category, Types.VARCHAR);
        return jdbc.query(ACTIVE_APPLICATIONS, params, APPLICATION);
    }

    @Override
    public Set<String> findActiveAppNames(Collection<String> appNames) {
        var params = new MapSqlParameterSource().addValue("names", textArray(appNames));
        return new HashSet<>(jdbc.queryForList(ACTIVE_APP_NAMES, params, String.class));
    }

    @Override
    public boolean computerExists(String computerId) {
        var params = new MapSqlParameterSource().addValue("computerId", computerId);
        return Boolean.TRUE.equals(jdbc.queryForObject(COMPUTER_EXISTS, params, Boolean.class));
    }

    @Override
    public Optional<ComputerSummary> findComputer(String computerId) {
        var params = new MapSqlParameterSource().addValue("computerId", computerId);
        return jdbc.query(ONE_COMPUTER, params, SUMMARY).stream().findFirst();
    }

    /**
     * Sends a Java list as a PostgreSQL text[] so it works with {@code = ANY (...)} and {@code cardinality(...)}.
     * Spring calls this when it binds the parameter; the connection builds the actual SQL array.
     */
    private static SqlTypeValue textArray(Collection<String> values) {
        Object[] elements = values.toArray();
        return (ps, paramIndex, sqlType, typeName) ->
                ps.setArray(paramIndex, ps.getConnection().createArrayOf("text", elements));
    }
}
