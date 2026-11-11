package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildCheck;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.groupproject.hardwareapi.service.BuildChecks.CANT_CHECK;
import static com.groupproject.hardwareapi.service.BuildChecks.OK;
import static com.groupproject.hardwareapi.service.BuildChecks.PROBLEM;
import static com.groupproject.hardwareapi.service.BuildChecks.WARNING;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every rule in {@link BuildChecks}, with made-up parts. The same cases as RuleTests in
 * pipeline_source/parts/test_build_checks.py, so the Java and Python versions answer alike.
 */
@UnitTest
class BuildChecksTest {

    // ------------------------------------------------------------------ made-up parts
    static PcPart.Cpu cpu(String socket, String arch, String family, int tdp, String igpu) {
        return new PcPart.Cpu("c", "CPU", "X", null, true, socket, "cpu-x", tdp, arch, family, igpu);
    }

    static PcPart.Cpu cpu() {
        return cpu("AM5", "Zen 4", "Raphael", 105, "AMD Radeon Graphics");
    }

    static PcPart.Motherboard board(String socket, String chipset, String size, String ram, int slots, int max,
                                    Integer sata) {
        return new PcPart.Motherboard("b", "Board", "X", null, true, socket, chipset, size, ram, slots, max, sata);
    }

    static PcPart.Motherboard board() {
        return board("AM5", "AMD B650", "ATX", "DDR5", 4, 192, 4);
    }

    static PcPart.Ram ram(String type, int sticks, int stickGb) {
        return new PcPart.Ram("r", "RAM", "X", null, true, type, sticks, BigDecimal.valueOf(stickGb),
                BigDecimal.valueOf((long) sticks * stickGb), 6000, null);
    }

    static PcPart.Gpu gpu(int tdp, int length, Integer six, Integer eight, Integer sixteen) {
        return new PcPart.Gpu("g", "GPU", "X", null, true, "gpu-x", tdp, BigDecimal.valueOf(length), null, six, eight,
                sixteen);
    }

    static PcPart.Gpu gpu() {
        return gpu(200, 300, 0, 2, 0);
    }

    static PcPart.Psu psu(String size, int watts, Integer eight, Integer sixteen) {
        return new PcPart.Psu("p", "PSU", "X", null, true, size, watts, null, null, eight == null ? null : 2, eight,
                sixteen);
    }

    static PcPart.Psu psu() {
        return psu("ATX", 750, 4, 0);
    }

    static PcPart.Case pcCase(List<String> boards, int maxGpu, Integer maxCooler, List<String> psus, Integer included) {
        return new PcPart.Case("k", "Case", "X", null, true, null, BigDecimal.valueOf(maxGpu),
                maxCooler == null ? null : BigDecimal.valueOf(maxCooler), included, boards, psus);
    }

    static PcPart.Case pcCase() {
        return pcCase(List.of("ATX", "Micro ATX", "Mini-ITX"), 350, 165, List.of("ATX"), null);
    }

    static PcPart.Cooler air(int height, String... sockets) {
        return new PcPart.Cooler("o", "Cooler", "X", null, true, false, BigDecimal.valueOf(height), null,
                List.of(sockets));
    }

    static PcPart.Cooler water(int radiator, String... sockets) {
        return new PcPart.Cooler("w", "Cooler", "X", null, true, true, null, BigDecimal.valueOf(radiator),
                List.of(sockets));
    }

    static PcPart.Storage drive(String size, String bus, String m2Length) {
        return new PcPart.Storage("s", "Drive", "X", null, true, "SSD", size, m2Length, bus, 1000);
    }

    static Map<String, String> statuses(List<BuildCheck> checks) {
        Map<String, String> out = new LinkedHashMap<>();
        checks.forEach(c -> out.put(c.check(), c.status()));
        return out;
    }

    static String status(List<BuildCheck> checks) {
        assertThat(checks).hasSize(1);
        return checks.get(0).status();
    }

    // ------------------------------------------------------------------ CPU and motherboard
    @Test
    void matchingSocketAndChipset() {
        assertThat(status(BuildChecks.cpuBoard(cpu(), board()))).isEqualTo(OK);
    }

    @Test
    void differentSocket() {
        List<BuildCheck> r = BuildChecks.cpuBoard(cpu("LGA 1700", "Alder Lake", "Alder Lake", 65, null), board());
        assertThat(status(r)).isEqualTo(PROBLEM);
        assertThat(r.get(0).message()).contains("LGA 1700");
    }

    @Test
    void sameSocketUnsupportedGeneration() {   // 8th-gen Intel on a 200-series board: LGA 1151 both
        assertThat(status(BuildChecks.cpuBoard(cpu("LGA 1151", "Coffee Lake", "Coffee Lake", 65, "x"),
                board("LGA 1151", "Intel Z270", "ATX", "DDR4", 4, 64, 6)))).isEqualTo(PROBLEM);
    }

    @Test
    void supportedAfterBiosUpdate() {          // Ryzen 9000 on a 600-series board
        List<BuildCheck> r = BuildChecks.cpuBoard(cpu("AM5", "Zen 5", "Granite Ridge", 120, "x"), board());
        assertThat(status(r)).isEqualTo(WARNING);
        assertThat(r.get(0).message()).contains("BIOS");
    }

    @Test
    void ravenRidgeOnB550Unsupported() {
        assertThat(status(BuildChecks.cpuBoard(cpu("AM4", "Zen", "Raven Ridge", 65, "x"),
                board("AM4", "AMD B550", "ATX", "DDR4", 4, 128, 6)))).isEqualTo(PROBLEM);
    }

    private static String answer(String arch, String chipset, String socket, String family) {
        return status(BuildChecks.cpuBoard(cpu(socket, arch, family, 65, "x"),
                board(socket, chipset, "ATX", "DDR4", 4, 64, 4)));
    }

    @Test
    void chipsetTableDetails() {               // cases the AMD/Intel source check changed or confirmed
        assertThat(answer("Kaby Lake", "Intel Z170", "LGA 1151", "Kaby Lake")).isEqualTo(WARNING);
        assertThat(answer("Kaby Lake", "Intel Z270", "LGA 1151", "Kaby Lake")).isEqualTo(OK);
        assertThat(answer("Coffee Lake", "Intel Z370", "LGA 1151", "Coffee Lake Refresh")).isEqualTo(WARNING);
        assertThat(answer("Coffee Lake", "Intel Z390", "LGA 1151", "Coffee Lake Refresh")).isEqualTo(OK);
        assertThat(answer("Rocket Lake", "Intel B460", "LGA 1200", "Rocket Lake")).isEqualTo(PROBLEM);
        assertThat(answer("Raptor Lake Refresh", "Intel B760", "LGA 1700", "Raptor Lake Refresh")).isEqualTo(WARNING);
        assertThat(answer("Zen", "AMD X570", "AM4", "Raven Ridge")).isEqualTo(OK);
        assertThat(answer("Zen", "AMD X570", "AM4", "Summit Ridge")).isEqualTo(PROBLEM);
        assertThat(answer("Zen 2", "AMD A320", "AM4", "Matisse")).isEqualTo(WARNING);
        assertThat(answer("Skylake", "Intel C236", "LGA 1151", "Skylake")).isEqualTo(WARNING);
    }

    @Test
    void unknownChipsetAsksToCheck() {
        assertThat(status(BuildChecks.cpuBoard(cpu(), board("AM5", "AMD Q999", "ATX", "DDR5", 4, 192, 4))))
                .isEqualTo(WARNING);
    }

    @Test
    void chipsetWithoutMakerPrefix() {
        assertThat(status(BuildChecks.cpuBoard(cpu(), board("AM5", "B850", "ATX", "DDR5", 4, 192, 4)))).isEqualTo(OK);
    }

    // ------------------------------------------------------------------ RAM
    @Test
    void ramFits() {
        assertThat(statuses(BuildChecks.ram(List.of(ram("DDR5", 2, 16)), board())))
                .containsExactly(Map.entry("ram_type", OK), Map.entry("ram_slots", OK), Map.entry("ram_max", OK));
    }

    @Test
    void wrongRamTypeStopsOtherRamChecks() {
        assertThat(statuses(BuildChecks.ram(List.of(ram("DDR4", 2, 16)), board())))
                .containsExactly(Map.entry("ram_type", PROBLEM));
    }

    @Test
    void tooManySticks() {
        assertThat(statuses(BuildChecks.ram(List.of(ram("DDR5", 4, 16)), board("AM5", "AMD B650", "ATX", "DDR5", 2,
                192, 4)))).containsEntry("ram_slots", PROBLEM);
    }

    @Test
    void overListedMaximumIsOnlyAWarning() {   // makers raise the maximum with BIOS updates
        assertThat(statuses(BuildChecks.ram(List.of(ram("DDR5", 2, 128)), board()))).containsEntry("ram_max", WARNING);
    }

    @Test
    void twoKitsAddUpAndWarn() {
        Map<String, String> two = statuses(BuildChecks.ram(List.of(ram("DDR5", 2, 16), ram("DDR5", 2, 16)), board()));
        assertThat(two).containsEntry("ram_slots", OK).containsEntry("ram_mixed", WARNING);
        Map<String, String> three = statuses(BuildChecks.ram(
                List.of(ram("DDR5", 2, 16), ram("DDR5", 2, 16), ram("DDR5", 2, 16)), board()));
        assertThat(three).containsEntry("ram_slots", PROBLEM);
    }

    // ------------------------------------------------------------------ case
    @Test
    void boardSizeListed() {
        assertThat(status(BuildChecks.boardCase(board(), pcCase()))).isEqualTo(OK);
    }

    @Test
    void smallerBoardThanListedFits() {
        assertThat(status(BuildChecks.boardCase(board("AM5", "AMD B650", "Mini-ITX", "DDR5", 2, 96, 4),
                pcCase(List.of("ATX"), 350, 165, List.of("ATX"), null)))).isEqualTo(OK);
    }

    @Test
    void biggerBoardThanListedIsAWarning() {   // case lists are sometimes incomplete (spot check)
        assertThat(status(BuildChecks.boardCase(board("AM5", "AMD X670E", "EATX", "DDR5", 4, 192, 6), pcCase())))
                .isEqualTo(WARNING);
    }

    @Test
    void gpuTooLong() {
        assertThat(status(BuildChecks.gpuCase(gpu(200, 360, 0, 2, 0), pcCase()))).isEqualTo(PROBLEM);
        assertThat(status(BuildChecks.gpuCase(gpu(200, 350, 0, 2, 0), pcCase()))).isEqualTo(OK);
    }

    // ------------------------------------------------------------------ cooler
    @Test
    void coolerSocket() {
        assertThat(status(BuildChecks.coolerCpu(air(155, "AM4", "AM5"), cpu()))).isEqualTo(OK);
        assertThat(status(BuildChecks.coolerCpu(air(155, "LGA 1700"), cpu()))).isEqualTo(PROBLEM);
    }

    @Test
    void coolerSameMounting() {
        assertThat(status(BuildChecks.coolerCpu(air(155, "LGA 1700"),
                cpu("LGA 1851", "Arrow Lake", "Arrow Lake", 125, "x")))).isEqualTo(OK);
        assertThat(status(BuildChecks.coolerCpu(air(155, "AM4"), cpu()))).isEqualTo(WARNING);
    }

    @Test
    void coolerHeight() {
        assertThat(status(BuildChecks.coolerCase(air(170, "AM5"), pcCase()))).isEqualTo(PROBLEM);
        assertThat(status(BuildChecks.coolerCase(air(165, "AM5"), pcCase()))).isEqualTo(OK);
    }

    @Test
    void coolerHeightUnknownIsNeverOk() {
        assertThat(status(BuildChecks.coolerCase(air(155, "AM5"),
                pcCase(List.of("ATX"), 350, null, List.of("ATX"), null)))).isEqualTo(CANT_CHECK);
    }

    @Test
    void waterCoolerCantBeChecked() {
        assertThat(status(BuildChecks.coolerCase(water(360, "AM5"), pcCase()))).isEqualTo(CANT_CHECK);
    }

    // ------------------------------------------------------------------ power
    @Test
    void powerEstimate() {   // CPU + GPU + 100 W for everything else
        assertThat(BuildChecks.powerEstimate(cpu(), gpu())).isEqualTo(405);
        assertThat(BuildChecks.powerEstimate(cpu("AM5", "Zen 4", "Raphael", 65, "x"), null)).isEqualTo(165);
    }

    @Test
    void wattage() {          // needs 405 W: below is a problem, below 405 x 1.3 = 526.5 a warning
        assertThat(status(BuildChecks.power(cpu(), gpu(), 400, "x"))).isEqualTo(PROBLEM);
        assertThat(status(BuildChecks.power(cpu(), gpu(), 500, "x"))).isEqualTo(WARNING);
        assertThat(status(BuildChecks.power(cpu(), gpu(), 550, "x"))).isEqualTo(OK);
    }

    @Test
    void connectors() {
        assertThat(status(BuildChecks.psuGpu(psu(), gpu()))).isEqualTo(OK);
        assertThat(status(BuildChecks.psuGpu(psu("ATX", 750, 1, 0), gpu()))).isEqualTo(PROBLEM);
    }

    @Test
    void sixPinCountsAsOnePlug() {
        assertThat(status(BuildChecks.psuGpu(psu("ATX", 750, 2, 0), gpu(200, 300, 1, 1, 0)))).isEqualTo(OK);
    }

    @Test
    void sixteenPinByAdapter() {
        PcPart.Gpu card = gpu(300, 300, 0, 0, 1);
        assertThat(status(BuildChecks.psuGpu(psu("ATX", 750, 3, 0), card))).isEqualTo(WARNING);
        assertThat(status(BuildChecks.psuGpu(psu("ATX", 750, 1, 0), card))).isEqualTo(PROBLEM);
        assertThat(status(BuildChecks.psuGpu(psu("ATX", 750, 4, 1), card))).isEqualTo(OK);
    }

    @Test
    void unknownConnectorsAreNeverOk() {
        assertThat(status(BuildChecks.psuGpu(psu("ATX", 750, null, null), gpu()))).isEqualTo(CANT_CHECK);
        assertThat(status(BuildChecks.psuGpu(psu(), gpu(200, 300, null, null, null)))).isEqualTo(CANT_CHECK);
    }

    @Test
    void psuSize() {
        assertThat(status(BuildChecks.psuCase(psu(), pcCase()))).isEqualTo(OK);
        assertThat(status(BuildChecks.psuCase(psu(), pcCase(List.of("ATX"), 350, 165, List.of("SFX"), null))))
                .isEqualTo(PROBLEM);
        assertThat(status(BuildChecks.psuCase(psu("SFX", 750, 4, 0), pcCase(List.of("ATX"), 350, 165, List.of(),
                null)))).isEqualTo(CANT_CHECK);
        assertThat(status(BuildChecks.psuCase(psu(), pcCase(List.of("ATX"), 350, 165, List.of("ATX"), 300))))
                .isEqualTo(WARNING);
    }

    // ------------------------------------------------------------------ storage and display
    @Test
    void sataPorts() {
        PcPart.Storage sata = drive("2.5in", "SATA", null);
        assertThat(status(BuildChecks.storage(List.of(sata, sata, sata, sata), board()))).isEqualTo(OK);
        assertThat(status(BuildChecks.storage(List.of(sata, sata, sata, sata, sata), board()))).isEqualTo(PROBLEM);
        assertThat(status(BuildChecks.storage(List.of(sata), board("AM5", "AMD B650", "ATX", "DDR5", 4, 192, null))))
                .isEqualTo(CANT_CHECK);
    }

    @Test
    void m2IsNeverOk() {
        assertThat(statuses(BuildChecks.storage(List.of(drive("M.2", "NVMe", "2280")), board())))
                .containsExactly(Map.entry("storage_m2", CANT_CHECK));
    }

    @Test
    void display() {
        PcPart.Cpu noGraphics = cpu("AM5", "Zen 4", "Raphael", 105, null);
        assertThat(status(BuildChecks.display(noGraphics, null))).isEqualTo(PROBLEM);
        assertThat(BuildChecks.display(noGraphics, gpu())).isEmpty();
        assertThat(BuildChecks.display(cpu(), null)).isEmpty();
    }

    // ------------------------------------------------------------------ the whole build
    @Test
    void partialBuildOnlyRunsChecksItCan() {
        var parts = new BuildChecks.Parts(cpu(), board(), List.of(), null, null, null, null, List.of());
        List<BuildCheck> checks = BuildChecks.run(parts);
        assertThat(statuses(checks)).containsExactly(Map.entry("cpu_socket", OK));
        assertThat(BuildChecks.verdict(checks)).isEqualTo(BuildChecks.WORKS);
    }

    @Test
    void verdict() {
        var wrongSocket = new BuildChecks.Parts(cpu("LGA 1700", "Alder Lake", "Alder Lake", 65, null), board(),
                List.of(), null, null, null, null, List.of());
        assertThat(BuildChecks.verdict(BuildChecks.run(wrongSocket))).isEqualTo(BuildChecks.WONT_WORK);
        var unknownHeight = new BuildChecks.Parts(cpu(), null, List.of(), null, null,
                pcCase(List.of("ATX"), 350, null, List.of("ATX"), null), air(155, "AM5"), List.of());
        assertThat(BuildChecks.verdict(BuildChecks.run(unknownHeight))).isEqualTo(BuildChecks.CHECK_NOTES);
    }

    @Test
    void aCaseWithItsOwnPowerSupply_isCheckedForWattage() {
        // no separate power supply: the case's built-in one (here 300 W) powers the build
        var smallCase = pcCase(List.of("Mini-ITX"), 350, 165, List.of(), 300);
        var cpuOnly = new BuildChecks.Parts(cpu(), null, List.of(), null, null, smallCase, null, List.of());
        assertThat(BuildChecks.run(cpuOnly)).filteredOn(c -> c.check().equals("psu_wattage"))
                .singleElement()
                .satisfies(c -> assertThat(c.message()).startsWith("The case's included power supply gives 300 W"));
        var withACard = new BuildChecks.Parts(cpu(), null, List.of(), gpu(), null, smallCase, null, List.of());
        assertThat(statuses(BuildChecks.run(withACard))).containsEntry("psu_wattage", PROBLEM);
        // a separate power supply wins over the case's
        var both = new BuildChecks.Parts(cpu(), null, List.of(), null, psu(), smallCase, null, List.of());
        assertThat(BuildChecks.run(both)).filteredOn(c -> c.check().equals("psu_wattage"))
                .singleElement()
                .satisfies(c -> assertThat(c.message()).startsWith("The power supply gives 750 W"));
    }

    @Test
    void m2SataDrives_getAnExtraNote() {
        List<BuildCheck> checks = BuildChecks.storage(List.of(drive("M.2", "SATA", "2280"), drive("M.2", "NVMe", "2242")),
                board());
        assertThat(checks).singleElement().satisfies(c -> {
            assertThat(c.status()).isEqualTo(BuildChecks.CANT_CHECK);
            assertThat(c.message()).contains("2 free M.2 slot(s) for 2242, 2280 drives")
                    .endsWith("Check the slots take M.2 SATA drives too.");
        });
    }

    @Test
    void numbersPrintLikePython() {
        assertThat(BuildChecks.n(new BigDecimal("267.010"))).isEqualTo("267.01");
        assertThat(BuildChecks.n(new BigDecimal("300.00"))).isEqualTo("300");
        assertThat(BuildChecks.n(16)).isEqualTo("16");
    }
}
