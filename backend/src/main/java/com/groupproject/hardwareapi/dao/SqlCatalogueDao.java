package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerFeatures;
import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import com.groupproject.hardwareapi.model.AppRequirementRow;
import com.groupproject.hardwareapi.model.CatalogueApp;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlTypeValue;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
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

    // Columns for one computer with its features (screen, battery, ports, wireless). LEFT JOIN: a computer with no
    // feature row still appears (with features null) unless a feature filter is set.
    private static final String COMPUTER_COLUMNS = """
            c.computer_id, c.brand, c.model, c.year, c.form_factor, c.os, c.ram_gb, c.ram_upgrade,
            c.storage_gb, c.storage_type, f.computer_id AS feature_id, f.display_in, f.battery_wh,
            f.battery_claimed_hours, f.usb_c_ports, f.thunderbolt_ports, f.usb_a_ports, f.hdmi_ports,
            f.displayport_ports, f.ethernet_ports, f.sd_card_slots, f.headphone_jacks, f.wifi_standard,
            f.bluetooth_version, f.spec_confidence
            """;

    // A port filter is "must have at least one"; Wi-Fi is compared by its position in the list oldest-to-newest.
    private static final String Q4_FIND_COMPUTERS = """
            SELECT %s
            FROM catalogue.computer c
            LEFT JOIN catalogue.computer_feature f ON f.computer_id = c.computer_id
            WHERE c.is_active
              AND (cardinality(:brands) = 0       OR c.brand       = ANY (:brands))
              AND (cardinality(:oses) = 0         OR c.os          = ANY (:oses))
              AND (cardinality(:formFactors) = 0  OR c.form_factor = ANY (:formFactors))
              AND (CAST(:minRamGb AS numeric) IS NULL OR c.ram_gb >= :minRamGb)
              AND (CAST(:minStorageGb AS numeric) IS NULL OR c.storage_gb >= :minStorageGb)
              AND (cardinality(:storageTypes) = 0 OR c.storage_type = ANY (:storageTypes))
              AND (CAST(:minDisplayIn AS numeric) IS NULL OR f.display_in >= :minDisplayIn)
              AND (CAST(:maxDisplayIn AS numeric) IS NULL OR f.display_in <= :maxDisplayIn)
              AND (CAST(:minBatteryWh AS numeric) IS NULL OR f.battery_wh >= :minBatteryWh)
              AND (NOT 'usb-c'       = ANY (:ports) OR f.usb_c_ports > 0)
              AND (NOT 'thunderbolt' = ANY (:ports) OR f.thunderbolt_ports > 0)
              AND (NOT 'usb-a'       = ANY (:ports) OR f.usb_a_ports > 0)
              AND (NOT 'hdmi'        = ANY (:ports) OR f.hdmi_ports > 0)
              AND (NOT 'displayport' = ANY (:ports) OR f.displayport_ports > 0)
              AND (NOT 'ethernet'    = ANY (:ports) OR f.ethernet_ports > 0)
              AND (NOT 'sd-card'     = ANY (:ports) OR f.sd_card_slots > 0)
              AND (NOT 'headphone'   = ANY (:ports) OR f.headphone_jacks > 0)
              AND (CAST(:minWifiRank AS integer) IS NULL
                   OR array_position(ARRAY['Wi-Fi 4', 'Wi-Fi 5', 'Wi-Fi 6', 'Wi-Fi 6E', 'Wi-Fi 7'], f.wifi_standard)
                      >= :minWifiRank)
              AND (CAST(:minBluetooth AS numeric) IS NULL OR f.bluetooth_version >= :minBluetooth)
            ORDER BY c.year DESC, c.brand, c.computer_id
            LIMIT :limit
            """.formatted(COMPUTER_COLUMNS);

    private static final String ONE_COMPUTER = """
            SELECT %s
            FROM catalogue.computer c
            LEFT JOIN catalogue.computer_feature f ON f.computer_id = c.computer_id
            WHERE c.computer_id = :computerId
            """.formatted(COMPUTER_COLUMNS);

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

    private static final String COMPUTER_BY_MODEL = """
            SELECT computer_id FROM catalogue.computer WHERE lower(model) = lower(:model) ORDER BY computer_id LIMIT 1
            """;

    private static final String APP_ID_BY_NAME = """
            SELECT app_id FROM catalogue.application WHERE lower(app_name) = lower(:appName) ORDER BY app_id LIMIT 1
            """;

    private static final String ONE_APP = """
            SELECT app_id, app_name, category, is_active FROM catalogue.application WHERE app_id = :appId
            """;

    private static final String APP_REQUIREMENTS = """
            SELECT os, availability, os_versions, min_cpu, min_ram_gb, min_gpu, min_vram_gb, min_storage_gb,
                   rec_cpu, rec_ram_gb, rec_gpu, rec_vram_gb, rec_storage_gb, notes, source_url
            FROM catalogue.app_requirement WHERE app_id = :appId ORDER BY os COLLATE "C"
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
            rs.getString("form_factor"), rs.getString("os"), rs.getBigDecimal("ram_gb"), rs.getString("ram_upgrade"),
            rs.getBigDecimal("storage_gb"), rs.getString("storage_type"),
            rs.getString("feature_id") == null ? null : new ComputerFeatures(
                    rs.getBigDecimal("display_in"), rs.getBigDecimal("battery_wh"),
                    rs.getBigDecimal("battery_claimed_hours"),
                    new ComputerFeatures.Ports(rs.getInt("usb_c_ports"), rs.getInt("thunderbolt_ports"),
                            rs.getInt("usb_a_ports"), rs.getInt("hdmi_ports"), rs.getInt("displayport_ports"),
                            rs.getInt("ethernet_ports"), rs.getInt("sd_card_slots"), rs.getInt("headphone_jacks")),
                    rs.getString("wifi_standard"), rs.getBigDecimal("bluetooth_version"),
                    rs.getString("spec_confidence")));

    private static final RowMapper<AppOnComputer> APP_ON_COMPUTER = (rs, i) -> new AppOnComputer(
            rs.getString("app_name"), rs.getString("category"), rs.getString("os"),
            rs.getString("verdict"), rs.getString("caveats"));

    private static final RowMapper<AppRequirementRow> APP_REQUIREMENT = (rs, i) -> new AppRequirementRow(
            rs.getString("os"), rs.getString("availability"), rs.getString("os_versions"),
            rs.getString("min_cpu"), rs.getObject("min_ram_gb", BigDecimal.class), rs.getString("min_gpu"),
            rs.getObject("min_vram_gb", BigDecimal.class), rs.getObject("min_storage_gb", BigDecimal.class),
            rs.getString("rec_cpu"), rs.getObject("rec_ram_gb", BigDecimal.class), rs.getString("rec_gpu"),
            rs.getObject("rec_vram_gb", BigDecimal.class), rs.getObject("rec_storage_gb", BigDecimal.class),
            rs.getString("notes"), rs.getString("source_url"));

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
                .addValue("minStorageGb", criteria.minStorageGb(), Types.NUMERIC)
                .addValue("storageTypes", textArray(criteria.storageTypes()))
                .addValue("minDisplayIn", criteria.minDisplayIn(), Types.NUMERIC)
                .addValue("maxDisplayIn", criteria.maxDisplayIn(), Types.NUMERIC)
                .addValue("minBatteryWh", criteria.minBatteryWh(), Types.NUMERIC)
                .addValue("ports", textArray(criteria.ports()))
                .addValue("minWifiRank", criteria.minWifiRank(), Types.INTEGER)
                .addValue("minBluetooth", criteria.minBluetooth(), Types.NUMERIC)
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
    public Optional<String> findComputerIdByModel(String model) {
        var params = new MapSqlParameterSource().addValue("model", model);
        return jdbc.queryForList(COMPUTER_BY_MODEL, params, String.class).stream().findFirst();
    }

    @Override
    public Optional<ComputerSummary> findComputer(String computerId) {
        var params = new MapSqlParameterSource().addValue("computerId", computerId);
        return jdbc.query(ONE_COMPUTER, params, SUMMARY).stream().findFirst();
    }

    @Override
    public Optional<Integer> findAppIdByName(String appName) {
        var params = new MapSqlParameterSource().addValue("appName", appName);
        return jdbc.queryForList(APP_ID_BY_NAME, params, Integer.class).stream().findFirst();
    }

    @Override
    public Optional<CatalogueApp> findApp(int appId) {
        var params = new MapSqlParameterSource().addValue("appId", appId);
        List<AppRequirementRow> requirements = jdbc.query(APP_REQUIREMENTS, params, APP_REQUIREMENT);
        return jdbc.query(ONE_APP, params, (rs, i) -> new CatalogueApp(rs.getInt("app_id"), rs.getString("app_name"),
                rs.getString("category"), rs.getBoolean("is_active"), requirements)).stream().findFirst();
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
