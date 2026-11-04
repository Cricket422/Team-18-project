package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildCheck;
import com.groupproject.hardwareapi.dto.PcPart;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The compatibility checks for a PC build: the same rules as pipeline_source/parts/build_checks.py, held to the same
 * answers by the builds in src/test/resources/pc-builder/known_builds.json (KnownBuildsTest and test_build_checks.py).
 *
 * <p>Each check answers {@link #OK}, {@link #WARNING} (probably works, but something to check or do, e.g. a BIOS
 * update), {@link #PROBLEM} (won't work as chosen) or {@link #CANT_CHECK} (the data doesn't say). Unknown data is
 * never treated as ok.
 */
public final class BuildChecks {

    public static final String OK = "ok";
    public static final String WARNING = "warning";
    public static final String PROBLEM = "problem";
    public static final String CANT_CHECK = "cant_check";
    private static final String BIOS = "bios";

    public static final String WORKS = "works";
    public static final String CHECK_NOTES = "check the notes";
    public static final String WONT_WORK = "won't work";

    /** Power supply sizing (our own rule of thumb): CPU + graphics card + this much for everything else. */
    public static final int OTHER_PARTS_W = 100;
    /** Below estimate x this is a warning: no headroom for boost power, ageing or upgrades. */
    public static final double HEADROOM = 1.3;

    // ------------------------------------------------------------------ what each chipset supports

    /** CPU generations, from the microarchitecture (or core family, where BuildCores puts "Refresh" there). */
    private static final Map<String, String> GENERATION = Map.ofEntries(
            Map.entry("Skylake", "intel-6"), Map.entry("Kaby Lake", "intel-7"), Map.entry("Coffee Lake", "intel-8"),
            Map.entry("Coffee Lake Refresh", "intel-9"), Map.entry("Comet Lake", "intel-10"),
            Map.entry("Rocket Lake", "intel-11"), Map.entry("Alder Lake", "intel-12"),
            Map.entry("Raptor Lake", "intel-13"), Map.entry("Raptor Lake Refresh", "intel-14"),
            Map.entry("Arrow Lake", "intel-arrow"), Map.entry("Zen", "zen"), Map.entry("Zen+", "zen+"),
            Map.entry("Zen 2", "zen2"), Map.entry("Zen 3", "zen3"), Map.entry("Zen 4", "zen4"),
            Map.entry("Zen 5", "zen5"));
    private static final Map<String, String> FAMILY_GENERATION = Map.of(
            "Coffee Lake Refresh", "intel-9", "Raven Ridge", "raven-ridge", "Picasso", "zen+");

    /**
     * chipset -> generation -> OK, BIOS (supported after a BIOS update) or PROBLEM. A generation or chipset not listed
     * gets a warning to check the board maker's CPU support list. Checked against Intel's and AMD's support
     * statements on 3 Nov 2026 (sources in pipeline_source/parts/README.md).
     */
    static final Map<String, Map<String, String>> CHIPSETS = chipsets();

    private static Map<String, Map<String, String>> chipsets() {
        Map<String, Map<String, String>> c = new HashMap<>();
        put(c, Map.of("intel-6", OK, "intel-7", BIOS, "intel-8", PROBLEM, "intel-9", PROBLEM),
                "H110", "B150", "H170", "Z170", "Q150", "Q170");
        put(c, Map.of("intel-6", OK, "intel-7", OK, "intel-8", PROBLEM, "intel-9", PROBLEM),
                "B250", "H270", "Z270", "Q250", "Q270");
        put(c, Map.of("intel-8", OK, "intel-9", BIOS, "intel-6", PROBLEM, "intel-7", PROBLEM),
                "H310", "B360", "H370", "Z370", "Q370");
        put(c, Map.of("intel-8", OK, "intel-9", OK, "intel-6", PROBLEM, "intel-7", PROBLEM), "B365", "Z390");
        put(c, Map.of("intel-10", OK, "intel-11", BIOS), "Z490", "H470", "Q470");
        put(c, Map.of("intel-10", OK, "intel-11", PROBLEM), "H410", "B460");
        put(c, Map.of("intel-10", OK, "intel-11", OK), "H510", "B560", "H570", "Z590", "Q570");
        put(c, Map.of("intel-12", OK, "intel-13", BIOS, "intel-14", BIOS), "H610", "B660", "H670", "Z690", "Q670");
        put(c, Map.of("intel-12", OK, "intel-13", OK, "intel-14", BIOS), "B760", "H770", "Z790");
        put(c, Map.of("intel-arrow", OK), "H810", "B860", "Z890");
        put(c, Map.of("zen", OK, "zen+", BIOS, "raven-ridge", BIOS, "zen2", BIOS, "zen3", BIOS), "B350", "X370");
        put(c, Map.of("zen", OK, "zen+", BIOS, "raven-ridge", BIOS, "zen3", BIOS), "A320");   // Zen 2: board maker
        put(c, Map.of("zen", OK, "zen+", OK, "raven-ridge", OK, "zen2", BIOS, "zen3", BIOS), "B450", "X470");
        put(c, Map.of("zen+", OK, "raven-ridge", OK, "zen2", OK, "zen3", BIOS, "zen", PROBLEM), "X570");
        put(c, Map.of("zen2", OK, "zen3", BIOS, "zen", PROBLEM, "zen+", PROBLEM, "raven-ridge", PROBLEM),
                "B550", "A520");
        put(c, Map.of("zen4", OK, "zen5", BIOS), "A620", "A620A", "B650", "B650E", "X670", "X670E");
        put(c, Map.of("zen4", OK, "zen5", OK), "B840", "B850", "X870", "X870E");
        return Map.copyOf(c);
    }

    private static void put(Map<String, Map<String, String>> table, Map<String, String> support, String... chipsets) {
        for (String chipset : chipsets) {
            table.put(chipset, support);
        }
    }

    /** A socket that uses the same cooler mounting as another (CPU socket, socket the cooler lists, status, note). */
    private record CoolerMount(String cpuSocket, String listed, String status, String note) { }

    private static final List<CoolerMount> COOLER_MOUNTS = List.of(
            new CoolerMount("LGA 1851", "LGA 1700", OK, "LGA 1851 uses the same cooler mounting as LGA 1700"),
            new CoolerMount("LGA 1200", "LGA 1151", OK, "LGA 1200 uses the same cooler mounting as LGA 1151"),
            new CoolerMount("LGA 1200", "LGA 1150", OK, "LGA 1200 uses the same cooler mounting as LGA 1150"),
            new CoolerMount("AM5", "AM4", WARNING, "the maker doesn't list AM5, but AM5 takes most AM4 coolers: check "
                    + "it doesn't need its own backplate"));

    /** Board sizes in order: a case that takes a size also takes the smaller ones (their screw holes are a subset). */
    private static final Map<String, Integer> BOARD_RANK = Map.ofEntries(
            Map.entry("Thin Mini-ITX", 1), Map.entry("Mini-ITX", 1), Map.entry("Mini DTX", 2), Map.entry("DTX", 2),
            Map.entry("Flex ATX", 3), Map.entry("Micro ATX", 3), Map.entry("ATX", 4), Map.entry("EATX", 5),
            Map.entry("XL ATX", 5), Map.entry("SSI CEB", 5), Map.entry("SSI EEB", 6));

    private BuildChecks() {
    }

    // ------------------------------------------------------------------ helpers

    private static BuildCheck check(String name, String status, String message) {
        return new BuildCheck(name, status, message);
    }

    /** 16, 267.01, 0.5: no trailing zeros, as Python's {:g}. */
    static String n(Number value) {
        BigDecimal d = value instanceof BigDecimal b ? b : new BigDecimal(value.toString());
        d = d.stripTrailingZeros();
        return (d.scale() < 0 ? d.setScale(0, RoundingMode.UNNECESSARY) : d).toPlainString();
    }

    static String chipsetName(PcPart.Motherboard board) {
        return board.chipset().replace("AMD ", "").replace("Intel ", "").trim();
    }

    static String generation(PcPart.Cpu cpu) {
        String fromFamily = cpu.coreFamily() == null ? null : FAMILY_GENERATION.get(cpu.coreFamily());
        return fromFamily != null ? fromFamily : GENERATION.get(cpu.microarchitecture());
    }

    // ------------------------------------------------------------------ the checks

    public static List<BuildCheck> cpuBoard(PcPart.Cpu cpu, PcPart.Motherboard board) {
        if (!cpu.socket().equals(board.socket())) {
            return List.of(check("cpu_socket", PROBLEM, "The CPU is " + cpu.socket() + " but the motherboard is "
                    + board.socket() + "."));
        }
        String chipset = chipsetName(board);
        String support = CHIPSETS.getOrDefault(chipset, Map.of()).get(String.valueOf(generation(cpu)));
        if (OK.equals(support)) {
            return List.of(check("cpu_socket", OK, cpu.socket() + " CPU on a " + chipset + " motherboard."));
        }
        if (BIOS.equals(support)) {
            return List.of(check("cpu_socket", WARNING, "The " + chipset + " chipset supports this CPU, but a board "
                    + "made before the CPU came out needs a BIOS update first (some boards can update without a CPU; "
                    + "otherwise ask the seller)."));
        }
        if (PROBLEM.equals(support)) {
            return List.of(check("cpu_socket", PROBLEM, "The socket matches, but " + chipset + " motherboards don't "
                    + "support " + cpu.microarchitecture() + " CPUs."));
        }
        return List.of(check("cpu_socket", WARNING, "The socket matches, but check that the " + chipset
                + " motherboard supports this CPU on the maker's CPU support list."));
    }

    public static List<BuildCheck> ram(List<PcPart.Ram> kits, PcPart.Motherboard board) {
        List<BuildCheck> results = new ArrayList<>();
        Set<String> types = new TreeSet<>();
        kits.forEach(k -> types.add(k.ramType()));
        if (!types.equals(Set.of(board.ramType()))) {
            types.remove(board.ramType());
            results.add(check("ram_type", PROBLEM, "The motherboard takes " + board.ramType() + ", not "
                    + String.join(", ", types) + "."));
            return results;
        }
        results.add(check("ram_type", OK, board.ramType() + " RAM in a " + board.ramType() + " motherboard."));
        int sticks = kits.stream().mapToInt(PcPart.Ram::sticks).sum();
        if (sticks > board.ramSlots()) {
            results.add(check("ram_slots", PROBLEM, sticks + " sticks of RAM but only " + board.ramSlots() + " slots."));
        } else {
            results.add(check("ram_slots", OK, sticks + " of " + board.ramSlots() + " RAM slots used."));
        }
        BigDecimal total = kits.stream().map(PcPart.Ram::capacityGb).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(BigDecimal.valueOf(board.ramMaxGb())) > 0) {
            results.add(check("ram_max", WARNING, n(total) + " GB is more than the " + board.ramMaxGb() + " GB the "
                    + "maker lists (newer BIOS versions sometimes raise the maximum)."));
        } else {
            results.add(check("ram_max", OK, n(total) + " GB, within the " + board.ramMaxGb() + " GB maximum."));
        }
        if (kits.size() > 1) {
            results.add(check("ram_mixed", WARNING, "More than one RAM kit: mixed kits don't always run together at "
                    + "their rated speed. One kit with all the sticks is safer."));
        }
        return results;
    }

    public static List<BuildCheck> boardCase(PcPart.Motherboard board, PcPart.Case pcCase) {
        String size = board.boardSize();
        List<String> takes = pcCase.boardSizes();
        if (takes.contains(size)) {
            return List.of(check("board_case", OK, "The case takes " + size + " motherboards."));
        }
        int largest = takes.stream().mapToInt(s -> BOARD_RANK.getOrDefault(s, 0)).max().orElse(0);
        if (BOARD_RANK.getOrDefault(size, 99) <= largest) {
            return List.of(check("board_case", OK, "The case takes larger boards than " + size + ", so a " + size
                    + " board fits."));
        }
        return List.of(check("board_case", WARNING, "The maker doesn't list " + size + " motherboards for this case "
                + "(it lists " + String.join(", ", takes) + "): check the case's specification before buying."));
    }

    public static List<BuildCheck> gpuCase(PcPart.Gpu gpu, PcPart.Case pcCase) {
        if (gpu.lengthMm().compareTo(pcCase.maxGpuMm()) > 0) {
            return List.of(check("gpu_length", PROBLEM, "The graphics card is " + n(gpu.lengthMm()) + " mm long; the "
                    + "case takes up to " + n(pcCase.maxGpuMm()) + " mm."));
        }
        return List.of(check("gpu_length", OK, "The " + n(gpu.lengthMm()) + " mm graphics card fits (the case takes "
                + "up to " + n(pcCase.maxGpuMm()) + " mm; on some cases that's with a drive cage removed)."));
    }

    public static List<BuildCheck> coolerCpu(PcPart.Cooler cooler, PcPart.Cpu cpu) {
        if (cooler.sockets().contains(cpu.socket())) {
            return List.of(check("cooler_socket", OK, "The cooler fits " + cpu.socket() + "."));
        }
        for (CoolerMount mount : COOLER_MOUNTS) {
            if (cpu.socket().equals(mount.cpuSocket()) && cooler.sockets().contains(mount.listed())) {
                String note = mount.note();
                return List.of(check("cooler_socket", mount.status(),
                        Character.toUpperCase(note.charAt(0)) + note.substring(1) + "."));
            }
        }
        return List.of(check("cooler_socket", PROBLEM, "The cooler isn't made for " + cpu.socket() + " (it fits "
                + String.join(", ", cooler.sockets()) + ")."));
    }

    public static List<BuildCheck> coolerCase(PcPart.Cooler cooler, PcPart.Case pcCase) {
        if (cooler.waterCooled()) {
            return List.of(check("cooler_case", CANT_CHECK, "Check the case has room for a " + n(cooler.radiatorMm())
                    + " mm radiator: the data doesn't record radiator space."));
        }
        if (pcCase.maxCoolerMm() == null) {
            return List.of(check("cooler_case", CANT_CHECK, "The cooler is " + n(cooler.heightMm()) + " mm tall, but "
                    + "the case's maximum cooler height isn't known."));
        }
        if (cooler.heightMm().compareTo(pcCase.maxCoolerMm()) > 0) {
            return List.of(check("cooler_case", PROBLEM, "The cooler is " + n(cooler.heightMm()) + " mm tall; the "
                    + "case takes up to " + n(pcCase.maxCoolerMm()) + " mm."));
        }
        return List.of(check("cooler_case", OK, "The " + n(cooler.heightMm()) + " mm cooler fits under the case's "
                + n(pcCase.maxCoolerMm()) + " mm limit."));
    }

    public static int powerEstimate(PcPart.Cpu cpu, PcPart.Gpu gpu) {
        return (cpu == null ? 0 : cpu.tdpW()) + (gpu == null ? 0 : gpu.tdpW()) + OTHER_PARTS_W;
    }

    public static List<BuildCheck> power(PcPart.Cpu cpu, PcPart.Gpu gpu, int watts, String source) {
        int need = powerEstimate(cpu, gpu);
        long advised = (long) Math.ceil(need * HEADROOM / 50) * 50;
        if (watts < need) {
            return List.of(check("psu_wattage", PROBLEM, "The " + source + " gives " + watts + " W; this build needs "
                    + "about " + need + " W. Choose at least " + advised + " W."));
        }
        if (watts < need * HEADROOM) {
            return List.of(check("psu_wattage", WARNING, "The " + source + " gives " + watts + " W against about "
                    + need + " W needed: little headroom. " + advised + " W or more is safer."));
        }
        return List.of(check("psu_wattage", OK, "The " + source + " gives " + watts + " W; this build needs about "
                + need + " W."));
    }

    public static List<BuildCheck> psuGpu(PcPart.Psu psu, PcPart.Gpu gpu) {
        if (gpu.pcie8Pin() == null) {
            return List.of(check("psu_connectors", CANT_CHECK, "The graphics card's power connectors aren't known."));
        }
        if (psu.pcie8Pin() == null) {
            return List.of(check("psu_connectors", CANT_CHECK, "The power supply's connectors aren't known."));
        }
        int need8 = gpu.pcie6Pin() + gpu.pcie8Pin();   // a 6+2-pin plug also fits a 6-pin socket
        int need16 = gpu.pcie16Pin();
        if (need8 > psu.pcie8Pin()) {
            return List.of(check("psu_connectors", PROBLEM, "The graphics card needs " + need8 + " PCIe 8-pin (or "
                    + "6-pin) connectors; the power supply has " + psu.pcie8Pin() + "."));
        }
        if (need16 > psu.pcie16Pin()) {
            if (psu.pcie8Pin() - need8 >= 2 * need16) {
                return List.of(check("psu_connectors", WARNING, "The graphics card needs a 16-pin (12VHPWR) connector "
                        + "the power supply doesn't have. The adapter from PCIe 8-pin plugs that comes with most such "
                        + "cards will work: check one is included."));
            }
            return List.of(check("psu_connectors", PROBLEM, "The graphics card needs a 16-pin (12VHPWR) connector, "
                    + "and the power supply has neither one nor enough PCIe 8-pin plugs for an adapter."));
        }
        return List.of(check("psu_connectors", OK, "The power supply has the connectors the graphics card needs."));
    }

    public static List<BuildCheck> psuCase(PcPart.Psu psu, PcPart.Case pcCase) {
        if (pcCase.includedPsuW() != null) {
            return List.of(check("psu_case", WARNING, "The case comes with a " + pcCase.includedPsuW() + " W power "
                    + "supply, so a separate one may not fit or be needed."));
        }
        if (pcCase.psuSizes().isEmpty()) {
            if ("ATX".equals(psu.psuSize()) && pcCase.boardSizes().contains("ATX")) {
                return List.of(check("psu_case", OK, "An ATX power supply in an ATX case."));
            }
            return List.of(check("psu_case", CANT_CHECK, "The power supply sizes the case takes aren't known: check "
                    + "it takes " + psu.psuSize() + "."));
        }
        if (pcCase.psuSizes().contains(psu.psuSize())) {
            return List.of(check("psu_case", OK, "The case takes " + psu.psuSize() + " power supplies."));
        }
        return List.of(check("psu_case", PROBLEM, "The case takes " + String.join(", ", pcCase.psuSizes())
                + " power supplies, not " + psu.psuSize() + "."));
    }

    public static List<BuildCheck> storage(List<PcPart.Storage> drives, PcPart.Motherboard board) {
        List<BuildCheck> results = new ArrayList<>();
        List<PcPart.Storage> sata = drives.stream()
                .filter(d -> "SATA".equals(d.bus()) && !"M.2".equals(d.driveSize())).toList();
        List<PcPart.Storage> m2 = drives.stream().filter(d -> "M.2".equals(d.driveSize())).toList();
        if (!sata.isEmpty()) {
            if (board == null || board.sataPorts() == null) {
                results.add(check("storage_sata", CANT_CHECK, sata.size() + " SATA drive(s): the motherboard's number "
                        + "of SATA ports isn't known."));
            } else if (sata.size() > board.sataPorts()) {
                results.add(check("storage_sata", PROBLEM, sata.size() + " SATA drives but the motherboard has "
                        + board.sataPorts() + " SATA ports."));
            } else {
                results.add(check("storage_sata", OK, sata.size() + " of " + board.sataPorts() + " SATA ports used."));
            }
        }
        if (!m2.isEmpty()) {
            boolean sataM2 = m2.stream().anyMatch(d -> "SATA".equals(d.bus()));
            Set<String> lengths = new TreeSet<>();
            m2.forEach(d -> lengths.add(d.m2Length()));
            results.add(check("storage_m2", CANT_CHECK, "Check the motherboard has " + m2.size() + " free M.2 slot(s) "
                    + "for " + String.join(", ", lengths) + " drives (M.2 slot data isn't reliable enough to use)."
                    + (sataM2 ? " Check the slots take M.2 SATA drives too." : "")));
        }
        return results;
    }

    public static List<BuildCheck> display(PcPart.Cpu cpu, PcPart.Gpu gpu) {
        if (gpu == null && (cpu.integratedGraphics() == null || cpu.integratedGraphics().isEmpty())) {
            return List.of(check("display", PROBLEM, "This CPU has no built-in graphics, so the build needs a "
                    + "graphics card."));
        }
        return List.of();
    }

    // ------------------------------------------------------------------ the whole build

    /** The parts of one build, already looked up. Lists are never null. */
    public record Parts(PcPart.Cpu cpu, PcPart.Motherboard motherboard, List<PcPart.Ram> ram, PcPart.Gpu gpu,
                        PcPart.Psu psu, PcPart.Case pcCase, PcPart.Cooler cooler, List<PcPart.Storage> storage) { }

    /** Every check the chosen parts allow, in a fixed order. */
    public static List<BuildCheck> run(Parts b) {
        List<BuildCheck> results = new ArrayList<>();
        if (b.cpu() != null && b.motherboard() != null) {
            results.addAll(cpuBoard(b.cpu(), b.motherboard()));
        }
        if (!b.ram().isEmpty() && b.motherboard() != null) {
            results.addAll(ram(b.ram(), b.motherboard()));
        }
        if (b.motherboard() != null && b.pcCase() != null) {
            results.addAll(boardCase(b.motherboard(), b.pcCase()));
        }
        if (b.gpu() != null && b.pcCase() != null) {
            results.addAll(gpuCase(b.gpu(), b.pcCase()));
        }
        if (b.cooler() != null && b.cpu() != null) {
            results.addAll(coolerCpu(b.cooler(), b.cpu()));
        }
        if (b.cooler() != null && b.pcCase() != null) {
            results.addAll(coolerCase(b.cooler(), b.pcCase()));
        }
        if (b.psu() != null && (b.cpu() != null || b.gpu() != null)) {
            results.addAll(power(b.cpu(), b.gpu(), b.psu().wattage(), "power supply"));
        } else if (b.pcCase() != null && b.pcCase().includedPsuW() != null && (b.cpu() != null || b.gpu() != null)) {
            results.addAll(power(b.cpu(), b.gpu(), b.pcCase().includedPsuW(), "case's included power supply"));
        }
        if (b.psu() != null && b.gpu() != null) {
            results.addAll(psuGpu(b.psu(), b.gpu()));
        }
        if (b.psu() != null && b.pcCase() != null) {
            results.addAll(psuCase(b.psu(), b.pcCase()));
        }
        if (!b.storage().isEmpty()) {
            results.addAll(storage(b.storage(), b.motherboard()));
        }
        if (b.cpu() != null && b.motherboard() != null && (b.psu() != null || b.pcCase() != null)) {
            results.addAll(display(b.cpu(), b.gpu()));   // looks like a whole build, not "will this CPU fit my board?"
        }
        return results;
    }

    public static String verdict(List<BuildCheck> checks) {
        if (checks.stream().anyMatch(c -> PROBLEM.equals(c.status()))) {
            return WONT_WORK;
        }
        if (checks.stream().anyMatch(c -> WARNING.equals(c.status()) || CANT_CHECK.equals(c.status()))) {
            return CHECK_NOTES;
        }
        return WORKS;
    }

    /** Parts a complete build still needs. */
    public static List<String> missing(Parts b) {
        List<String> missing = new ArrayList<>();
        if (b.cpu() == null) {
            missing.add("cpu");
        }
        if (b.motherboard() == null) {
            missing.add("motherboard");
        }
        if (b.ram().isEmpty()) {
            missing.add("ram");
        }
        if (b.psu() == null) {
            missing.add("psu");
        }
        if (b.pcCase() == null) {
            missing.add("case");
        }
        if (b.storage().isEmpty()) {
            missing.add("storage");
        }
        if (b.cpu() != null && b.cooler() == null) {
            missing.add("cooler (unless the CPU comes with one)");
        }
        return missing;
    }
}
