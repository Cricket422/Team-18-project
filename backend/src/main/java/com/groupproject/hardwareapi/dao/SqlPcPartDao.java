package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.PcPart;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** PostgreSQL implementation of {@link PcPartDao}. Active unless the "in-memory" profile is on. */
@Repository
@Profile("!in-memory")
public class SqlPcPartDao implements PcPartDao {

    private static final String COMMON = "p.part_id, p.name, p.brand, p.maker_url, p.is_active";
    private static final String WHERE = "WHERE p.part_id = ANY(CAST(:ids AS uuid[]))";

    private static final String CPUS = """
            SELECT %s, t.socket, t.component_id, t.tdp_w, t.microarchitecture, t.core_family, t.integrated_graphics
            FROM catalogue.part p JOIN catalogue.part_cpu t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private static final String BOARDS = """
            SELECT %s, t.socket, t.chipset, t.board_size, t.ram_type, t.ram_slots, t.ram_max_gb, t.sata_ports
            FROM catalogue.part p JOIN catalogue.part_motherboard t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private static final String RAM = """
            SELECT %s, t.ram_type, t.sticks, t.stick_gb, t.capacity_gb, t.speed_mts, t.cas_latency
            FROM catalogue.part p JOIN catalogue.part_ram t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private static final String GPUS = """
            SELECT %s, t.component_id, t.tdp_w, t.length_mm, t.slot_width, t.pcie_6_pin, t.pcie_8_pin, t.pcie_16_pin
            FROM catalogue.part p JOIN catalogue.part_gpu t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private static final String PSUS = """
            SELECT %s, t.psu_size, t.wattage, t.efficiency, t.modular, t.eps_8_pin, t.pcie_8_pin, t.pcie_16_pin
            FROM catalogue.part p JOIN catalogue.part_psu t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private static final String CASES = """
            SELECT %s, t.case_style, t.max_gpu_mm, t.max_cooler_mm, t.included_psu_w,
                   ARRAY(SELECT b.board_size FROM catalogue.case_board_size b
                         WHERE b.part_id = p.part_id ORDER BY b.board_size COLLATE "C") AS board_sizes,
                   ARRAY(SELECT s.psu_size FROM catalogue.case_psu_size s
                         WHERE s.part_id = p.part_id ORDER BY s.psu_size COLLATE "C") AS psu_sizes
            FROM catalogue.part p JOIN catalogue.part_case t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private static final String COOLERS = """
            SELECT %s, t.water_cooled, t.height_mm, t.radiator_mm,
                   ARRAY(SELECT s.socket FROM catalogue.cooler_socket s
                         WHERE s.part_id = p.part_id ORDER BY s.socket COLLATE "C") AS sockets
            FROM catalogue.part p JOIN catalogue.part_cooler t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private static final String STORAGE = """
            SELECT %s, t.storage_type, t.drive_size, t.m2_length, t.interface, t.capacity_gb
            FROM catalogue.part p JOIN catalogue.part_storage t USING (part_id) %s
            """.formatted(COMMON, WHERE);

    private final NamedParameterJdbcTemplate jdbc;

    public SqlPcPartDao(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, PcPart> findParts(Collection<String> partIds) {
        String[] ids = partIds.stream().filter(SqlPcPartDao::isUuid).distinct().toArray(String[]::new);
        Map<String, PcPart> parts = new LinkedHashMap<>();
        if (ids.length == 0) {
            return parts;
        }
        var params = new MapSqlParameterSource("ids", ids);
        for (var query : List.<Map.Entry<String, RowMapper<PcPart>>>of(
                Map.entry(CPUS, SqlPcPartDao::cpu), Map.entry(BOARDS, SqlPcPartDao::board),
                Map.entry(RAM, SqlPcPartDao::ram), Map.entry(GPUS, SqlPcPartDao::gpu),
                Map.entry(PSUS, SqlPcPartDao::psu), Map.entry(CASES, SqlPcPartDao::pcCase),
                Map.entry(COOLERS, SqlPcPartDao::cooler), Map.entry(STORAGE, SqlPcPartDao::storage))) {
            for (PcPart part : jdbc.query(query.getKey(), params, query.getValue())) {
                parts.put(part.partId(), part);
            }
        }
        return parts;
    }

    static boolean isUuid(String id) {
        if (id == null || id.length() != 36) {
            return false;
        }
        try {
            UUID.fromString(id);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ row mappers

    private static Integer integer(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static BigDecimal decimal(ResultSet rs, String column) throws SQLException {
        return PcParts.plain(rs.getBigDecimal(column));
    }

    private static List<String> list(ResultSet rs, String column) throws SQLException {
        Array array = rs.getArray(column);
        return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
    }

    private static PcPart cpu(ResultSet rs, int row) throws SQLException {
        return new PcPart.Cpu(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getString("socket"),
                rs.getString("component_id"), rs.getInt("tdp_w"), rs.getString("microarchitecture"),
                rs.getString("core_family"), rs.getString("integrated_graphics"));
    }

    private static PcPart board(ResultSet rs, int row) throws SQLException {
        return new PcPart.Motherboard(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getString("socket"), rs.getString("chipset"),
                rs.getString("board_size"), rs.getString("ram_type"), rs.getInt("ram_slots"), rs.getInt("ram_max_gb"),
                integer(rs, "sata_ports"));
    }

    private static PcPart ram(ResultSet rs, int row) throws SQLException {
        return new PcPart.Ram(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getString("ram_type"), rs.getInt("sticks"),
                decimal(rs, "stick_gb"), decimal(rs, "capacity_gb"), rs.getInt("speed_mts"),
                integer(rs, "cas_latency"));
    }

    private static PcPart gpu(ResultSet rs, int row) throws SQLException {
        return new PcPart.Gpu(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getString("component_id"),
                rs.getInt("tdp_w"), decimal(rs, "length_mm"), decimal(rs, "slot_width"),
                integer(rs, "pcie_6_pin"), integer(rs, "pcie_8_pin"), integer(rs, "pcie_16_pin"));
    }

    private static PcPart psu(ResultSet rs, int row) throws SQLException {
        return new PcPart.Psu(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getString("psu_size"), rs.getInt("wattage"),
                rs.getString("efficiency"), rs.getString("modular"), integer(rs, "eps_8_pin"),
                integer(rs, "pcie_8_pin"), integer(rs, "pcie_16_pin"));
    }

    private static PcPart pcCase(ResultSet rs, int row) throws SQLException {
        return new PcPart.Case(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getString("case_style"),
                decimal(rs, "max_gpu_mm"), decimal(rs, "max_cooler_mm"), integer(rs, "included_psu_w"),
                list(rs, "board_sizes"), list(rs, "psu_sizes"));
    }

    private static PcPart cooler(ResultSet rs, int row) throws SQLException {
        return new PcPart.Cooler(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getBoolean("water_cooled"),
                decimal(rs, "height_mm"), decimal(rs, "radiator_mm"), list(rs, "sockets"));
    }

    private static PcPart storage(ResultSet rs, int row) throws SQLException {
        return new PcPart.Storage(rs.getString("part_id"), rs.getString("name"), rs.getString("brand"),
                rs.getString("maker_url"), rs.getBoolean("is_active"), rs.getString("storage_type"),
                rs.getString("drive_size"), rs.getString("m2_length"), rs.getString("interface"),
                rs.getInt("capacity_gb"));
    }
}
