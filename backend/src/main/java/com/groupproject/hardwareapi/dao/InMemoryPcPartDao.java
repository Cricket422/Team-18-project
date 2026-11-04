package com.groupproject.hardwareapi.dao;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.groupproject.hardwareapi.dto.PcPart;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Serves the PC parts in sample-pc-parts.json (written by tools/make_sample_parts.py), mirroring
 * {@link SqlPcPartDao}. Active with the "in-memory" profile; PcPartDaoContractTest checks both give the same answers.
 */
@Repository
@Profile("in-memory")
public class InMemoryPcPartDao implements PcPartDao {

    record PartRow(String partId, String partType, String name, String brand, String makerUrl,
                   @JsonProperty("is_active") Boolean active) { }

    record CpuRow(String partId, String socket, String componentId, int tdpW, String microarchitecture,
                  String coreFamily, String integratedGraphics) { }

    record BoardRow(String partId, String socket, String chipset, String boardSize, String ramType, int ramSlots,
                    int ramMaxGb, Integer sataPorts) { }

    record RamRow(String partId, String ramType, int sticks, BigDecimal stickGb, int speedMts, Integer casLatency) { }

    record GpuRow(String partId, String componentId, int tdpW, BigDecimal lengthMm, BigDecimal slotWidth,
                  @JsonProperty("pcie_6_pin") Integer pcie6Pin, @JsonProperty("pcie_8_pin") Integer pcie8Pin,
                  @JsonProperty("pcie_16_pin") Integer pcie16Pin) { }

    record PsuRow(String partId, String psuSize, int wattage, String efficiency, String modular,
                  @JsonProperty("eps_8_pin") Integer eps8Pin, @JsonProperty("pcie_8_pin") Integer pcie8Pin,
                  @JsonProperty("pcie_16_pin") Integer pcie16Pin) { }

    record CaseRow(String partId, String caseStyle, BigDecimal maxGpuMm, BigDecimal maxCoolerMm,
                   Integer includedPsuW) { }

    record CoolerRow(String partId, boolean waterCooled, BigDecimal heightMm, BigDecimal radiatorMm) { }

    record StorageRow(String partId, String storageType, String driveSize, String m2Length,
                      @JsonProperty("interface") String bus, int capacityGb) { }

    record ListRow(String partId, String boardSize, String psuSize, String socket) { }

    record SampleParts(List<PartRow> part, List<CpuRow> partCpu, List<BoardRow> partMotherboard,
                       List<RamRow> partRam, List<GpuRow> partGpu, List<PsuRow> partPsu, List<CaseRow> partCase,
                       List<CoolerRow> partCooler, List<StorageRow> partStorage, List<ListRow> caseBoardSize,
                       List<ListRow> casePsuSize, List<ListRow> coolerSocket) { }

    private final Map<String, PcPart> parts = new HashMap<>();

    public InMemoryPcPartDao() {
        SampleParts data = load("/sample-pc-parts.json");
        Map<String, PartRow> common = data.part().stream().collect(Collectors.toMap(PartRow::partId, Function.identity()));
        Map<String, List<String>> boardSizes = grouped(data.caseBoardSize(), ListRow::boardSize);
        Map<String, List<String>> psuSizes = grouped(data.casePsuSize(), ListRow::psuSize);
        Map<String, List<String>> sockets = grouped(data.coolerSocket(), ListRow::socket);

        for (CpuRow r : data.partCpu()) {
            PartRow p = common.get(r.partId());
            add(new PcPart.Cpu(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.socket(), r.componentId(),
                    r.tdpW(), r.microarchitecture(), r.coreFamily(), r.integratedGraphics()));
        }
        for (BoardRow r : data.partMotherboard()) {
            PartRow p = common.get(r.partId());
            add(new PcPart.Motherboard(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.socket(),
                    r.chipset(), r.boardSize(), r.ramType(), r.ramSlots(), r.ramMaxGb(), r.sataPorts()));
        }
        for (RamRow r : data.partRam()) {
            PartRow p = common.get(r.partId());
            BigDecimal capacity = r.stickGb().multiply(BigDecimal.valueOf(r.sticks()));   // as the database works it out
            add(new PcPart.Ram(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.ramType(), r.sticks(),
                    PcParts.plain(r.stickGb()), PcParts.plain(capacity), r.speedMts(), r.casLatency()));
        }
        for (GpuRow r : data.partGpu()) {
            PartRow p = common.get(r.partId());
            add(new PcPart.Gpu(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.componentId(), r.tdpW(),
                    PcParts.plain(r.lengthMm()), PcParts.plain(r.slotWidth()), r.pcie6Pin(), r.pcie8Pin(),
                    r.pcie16Pin()));
        }
        for (PsuRow r : data.partPsu()) {
            PartRow p = common.get(r.partId());
            add(new PcPart.Psu(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.psuSize(), r.wattage(),
                    r.efficiency(), r.modular(), r.eps8Pin(), r.pcie8Pin(), r.pcie16Pin()));
        }
        for (CaseRow r : data.partCase()) {
            PartRow p = common.get(r.partId());
            add(new PcPart.Case(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.caseStyle(),
                    PcParts.plain(r.maxGpuMm()), PcParts.plain(r.maxCoolerMm()), r.includedPsuW(),
                    boardSizes.getOrDefault(r.partId(), List.of()), psuSizes.getOrDefault(r.partId(), List.of())));
        }
        for (CoolerRow r : data.partCooler()) {
            PartRow p = common.get(r.partId());
            add(new PcPart.Cooler(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.waterCooled(),
                    PcParts.plain(r.heightMm()), PcParts.plain(r.radiatorMm()),
                    sockets.getOrDefault(r.partId(), List.of())));
        }
        for (StorageRow r : data.partStorage()) {
            PartRow p = common.get(r.partId());
            add(new PcPart.Storage(p.partId(), p.name(), p.brand(), p.makerUrl(), active(p), r.storageType(),
                    r.driveSize(), r.m2Length(), r.bus(), r.capacityGb()));
        }
    }

    @Override
    public Map<String, PcPart> findParts(Collection<String> partIds) {
        Map<String, PcPart> found = new LinkedHashMap<>();
        for (String id : partIds) {
            if (SqlPcPartDao.isUuid(id) && parts.containsKey(id.toLowerCase())) {
                found.put(id.toLowerCase(), parts.get(id.toLowerCase()));
            }
        }
        return found;
    }

    @Override
    public List<PcPart> searchParts(String partType, List<String> words) {
        if (!PcPart.TYPES.contains(partType)) {
            throw new IllegalArgumentException("Unknown part type " + partType);
        }
        return parts.values().stream()
                .filter(p -> p.partType().equals(partType) && p.active())
                .filter(p -> {
                    String text = (p.brand() + " " + p.name()).toLowerCase(Locale.ROOT);
                    return words.stream().allMatch(text::contains);
                })
                .sorted(Comparator.comparing(PcPart::brand).thenComparing(PcPart::name).thenComparing(PcPart::partId))
                .toList();
    }

    private void add(PcPart part) {
        parts.put(part.partId(), part);
    }

    private static boolean active(PartRow p) {
        return p.active() == null || p.active();   // the sample file only lists active parts
    }

    /** part_id -> values, in plain character order (as the SQL version's ORDER BY ... COLLATE "C"). */
    private static Map<String, List<String>> grouped(List<ListRow> rows, Function<ListRow, String> value) {
        return rows.stream().collect(Collectors.groupingBy(ListRow::partId,
                Collectors.collectingAndThen(Collectors.mapping(value, Collectors.toList()),
                        list -> list.stream().sorted().toList())));
    }

    private static SampleParts load(String resource) {
        ObjectMapper mapper = new ObjectMapper()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = InMemoryPcPartDao.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + resource);
            }
            return mapper.readValue(in, SampleParts.class);
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't read " + resource, e);
        }
    }
}
