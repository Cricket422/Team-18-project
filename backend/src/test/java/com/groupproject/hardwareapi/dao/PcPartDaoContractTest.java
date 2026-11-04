package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.PcPart;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Checks {@link PcPartDao} against sample-pc-parts.json. Subclasses supply the DAO, so the in-memory and SQL versions
 * must return identical parts.
 */
abstract class PcPartDaoContractTest {

    static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";
    static final String BOARD = "578fa78a-0ece-4592-ac81-d9bfbf4ace8e";
    static final String RAM = "ef29d4c6-3a70-42cc-9952-34d38eeed6ad";
    static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";
    static final String PSU = "14850433-fda4-4b97-9f26-5565dc606b19";
    static final String CASE = "af6bc043-68a5-4e6f-a632-65fc79050cea";
    static final String COOLER = "0b849da6-5d34-4623-b50d-8565cbbfdefe";
    static final String HDD = "6dd0af31-deb3-4af5-9f94-a234c4426f95";

    protected abstract PcPartDao dao();

    private PcPart one(String id) {
        Map<String, PcPart> found = dao().findParts(List.of(id));
        assertThat(found).containsOnlyKeys(id.toLowerCase());
        return found.get(id.toLowerCase());
    }

    @Test
    void findsEachTypeWithAllItsFields() {
        assertThat(one(CPU)).isEqualTo(new PcPart.Cpu(CPU, "AMD Ryzen 7 7800X3D", "AMD",
                "https://www.amd.com/en/products/processors/desktops/ryzen/7000-series/amd-ryzen-7-7800x3d.html", true,
                "AM5", "cpu-ryzen-7-7800x3d", 120, "Zen 4", "Raphael", "AMD Radeon Graphics"));
        assertThat(one(BOARD)).isEqualTo(new PcPart.Motherboard(BOARD, "ASRock B650 Pro RS WiFi DDR5 ATX", "ASRock",
                null, true, "AM5", "AMD B650", "ATX", "DDR5", 4, 256, 4));
        assertThat(one(RAM)).isEqualTo(new PcPart.Ram(RAM, "ADATA XPG ARMAX DDR5-6000 32 (2x16GB) CL30 Black", "ADATA",
                "https://www.xpg.com/ne/xpg/dram-modules-armax-ddr5", true, "DDR5", 2, new BigDecimal("16"),
                new BigDecimal("32"), 6000, 30));
        assertThat(one(GPU)).isEqualTo(new PcPart.Gpu(GPU, "ASUS Dual GeForce RTX 4070 12GB GDDR6X", "ASUS",
                "https://www.asus.com/ph/motherboards-components/graphics-cards/dual/dual-rtx4070-12g/techspec/", true,
                "gpu-rtx-4070", 200, new BigDecimal("267.01"), new BigDecimal("2"), 0, 1, 0));
        assertThat(one(PSU)).isEqualTo(new PcPart.Psu(PSU, "ADATA XPG KYBER Black 850W Non-Modular 80+ Gold Certified",
                "ADATA", null, true, "ATX", 850, "80+ Gold", "Non-Modular", 2, 2, 1));
        assertThat(one(CASE)).isEqualTo(new PcPart.Case(CASE,
                "APNX V1 ATX Mid Tower Black / Brown with Tempered Glass Side Panel", "APNX",
                "https://www.apnx.com/product/v1/", true, "ATX Mid Tower", new BigDecimal("395"), new BigDecimal("170"),
                null, List.of("ATX", "Micro ATX", "Mini-ITX"), List.of("ATX")));
        assertThat(one(COOLER)).isEqualTo(new PcPart.Cooler(COOLER, "ARCTIC Freezer 34 CO Air 157mm Black / Silver",
                "ARCTIC", null, true, false, new BigDecimal("157"), null,
                List.of("AM4", "AM5", "LGA 1150", "LGA 1151", "LGA 1155", "LGA 1156", "LGA 1200", "LGA 1700",
                        "LGA 1851", "LGA 2011", "LGA 2066")));
        assertThat(one(HDD)).isEqualTo(new PcPart.Storage(HDD, "Hitachi 0B36040 4TB 3.5\" HDD 7200RPM SATA 6.0 Gb/s",
                "Hitachi", null, true, "HDD", "3.5in", null, "SATA", 4000));
    }

    @Test
    void unknownValuesAreNull() {
        PcPart.Psu psu = (PcPart.Psu) one("01467667-ee75-4810-8d4d-dbc76dc815d0");
        assertThat(psu.eps8Pin()).isNull();
        assertThat(psu.pcie8Pin()).isNull();
        assertThat(psu.pcie16Pin()).isNull();
        assertThat(((PcPart.Motherboard) one("015dcb05-332e-4cad-8696-9b169b99652c")).sataPorts()).isNull();
        PcPart.Cooler water = (PcPart.Cooler) one("0036141f-678c-4301-ba67-71087932632a");
        assertThat(water.waterCooled()).isTrue();
        assertThat(water.heightMm()).isNull();
        assertThat(water.radiatorMm()).isEqualTo(new BigDecimal("240"));
    }

    @Test
    void findsSeveralAtOnce_ignoringUnknownAndMalformedIds() {
        Map<String, PcPart> found = dao().findParts(List.of(CPU, GPU, "00000000-0000-0000-0000-000000000000",
                "not-a-uuid", "", CPU));
        assertThat(found).containsOnlyKeys(CPU, GPU);
        assertThat(found.get(GPU).partType()).isEqualTo("gpu");
    }

    @Test
    void idsAreCaseInsensitive() {
        assertThat(one(CPU.toUpperCase()).partId()).isEqualTo(CPU);
    }

    @Test
    void nothingAskedNothingFound() {
        assertThat(dao().findParts(List.of())).isEmpty();
    }

    // ------------------------------------------------------------------ searchParts

    private List<String> names(String type, String... words) {
        return dao().searchParts(type, List.of(words)).stream().map(PcPart::name).toList();
    }

    @Test
    void search_everyWordMustMatch() {
        assertThat(names("motherboard", "b650")).containsExactly("ASRock B650 Pro RS WiFi DDR5 ATX", "MSI PRO B650M-P");
        assertThat(names("motherboard", "b650", "msi")).containsExactly("MSI PRO B650M-P");
        assertThat(names("motherboard", "b650", "lga1700")).isEmpty();
    }

    @Test
    void search_ignoresCaseInTheData() {   // words arrive in lower case; names are as the makers write them
        assertThat(names("motherboard", "asrock", "x870")).containsExactly("ASROCK X870 Challenger WIFI");
    }

    @Test
    void search_noWordsListsTheWholeType_byMakerThenName() {
        List<PcPart> boards = dao().searchParts("motherboard", List.of());
        assertThat(boards).hasSize(11).allMatch(p -> p.partType().equals("motherboard") && p.active());
        assertThat(boards.get(0).name()).isEqualTo("ASROCK PHANTOM GAMING B760I LIGHTNING WIFI LGA1700 DDR5 MINI-ITX");
        assertThat(boards.get(10).name()).isEqualTo("MSI PRO B650M-P");
        assertThat(dao().searchParts("storage", List.of())).hasSize(7);
        assertThat(dao().searchParts("cpu", List.of())).hasSize(11);
    }

    @Test
    void search_returnsWholeParts() {
        PcPart.Gpu gpu = (PcPart.Gpu) dao().searchParts("gpu", List.of("rtx", "4070")).get(0);
        assertThat(gpu).isEqualTo(one(GPU));
    }

    @Test
    void search_unknownTypeIsAMistake() {
        assertThatThrownBy(() -> dao().searchParts("tpu", List.of())).isInstanceOf(IllegalArgumentException.class);
    }
}
