package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dao.PcPartDao;
import com.groupproject.hardwareapi.dto.BuildAppCheck;
import com.groupproject.hardwareapi.dto.BuildCheck;
import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildNeeds;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.BuildSoftwareCheck;
import com.groupproject.hardwareapi.dto.BuildSoftwareRequest;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.PcBuildRecommendation;
import com.groupproject.hardwareapi.dto.PcBuildRecommendationRequest;
import com.groupproject.hardwareapi.dto.PcBuildSuggestion;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.dto.SuggestedPart;
import com.groupproject.hardwareapi.model.PartRequirement;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Suggests a PC to build for a set of apps. The parts data has no prices, so each part is the <em>least powerful
 * one that's enough</em> (the same rule as the upgrade suggestions), so users don't overbuy:
 *
 * <ol>
 *   <li>Work out what the apps need together ({@link BuildNeeds}).</li>
 *   <li>CPU: the lowest-scoring one of that maker that's fast enough. Graphics card: the lowest-scoring one that's
 *       enough, or none when no app needs one and the CPU has built-in graphics.</li>
 *   <li>Then the motherboard, RAM, storage, power supply, case and cooler, each the first in a sensible order that
 *       passes every compatibility check with the parts already picked (see {@link #pick}).</li>
 *   <li>Check the finished build, and what it can run, with the same code as the PC builder.</li>
 * </ol>
 */
@Service
public class BuildRecommendationServiceImpl implements BuildRecommendationService {

    /** Room for the operating system and updates, on top of the apps (Windows 11 asks for 64 GB). */
    static final BigDecimal OS_STORAGE_GB = new BigDecimal("64");
    /** RAM when no app says: enough for a usable PC today. */
    static final BigDecimal DEFAULT_RAM_MIN = new BigDecimal("8"), DEFAULT_RAM_REC = new BigDecimal("16");
    /** The smallest drive worth suggesting, so there's room to grow (an 80 GB SSD is enough on paper, not in use). */
    static final BigDecimal DEFAULT_STORAGE_MIN = new BigDecimal("256"), DEFAULT_STORAGE_REC = new BigDecimal("512");
    /** Usual RAM speeds, preferred over the slowest or fastest kits. */
    static final Map<String, Integer> USUAL_SPEED = Map.of("DDR4", 3200, "DDR5", 5600);
    /** Most cases take Micro ATX and ATX boards, so they come first. */
    static final List<String> BOARD_ORDER = List.of("Micro ATX", "ATX", "Mini-ITX");
    static final List<String> BRANDS = List.of("AMD", "Intel");
    /** Platforms whose CPUs and boards are still sold new (for "newParts"). */
    static final List<String> CURRENT_SOCKETS = List.of("AM4", "AM5", "LGA 1700", "LGA 1851");
    /** How many CPUs (least powerful first) to try building around before giving up on a maker. */
    static final int CPUS_TO_TRY = 10;

    private final PcPartDao parts;
    private final ComponentDao componentDao;
    private final CatalogueDao catalogueDao;
    private final BuildService buildService;
    private final BuildSoftwareService softwareService;

    public BuildRecommendationServiceImpl(PcPartDao parts, ComponentDao componentDao, CatalogueDao catalogueDao,
                                          BuildService buildService, BuildSoftwareService softwareService) {
        this.parts = parts;
        this.componentDao = componentDao;
        this.catalogueDao = catalogueDao;
        this.buildService = buildService;
        this.softwareService = softwareService;
    }

    @Override
    public PcBuildRecommendation recommend(PcBuildRecommendationRequest request) {
        List<String> apps = AppNames.clean(catalogueDao, request.apps());
        boolean recommended = request.target().equals("recommended");
        List<PartRequirement> requirements = componentDao.findPartRequirements(request.os(), apps);

        List<String> notPossible = new ArrayList<>();
        List<PartRequirement> usable = new ArrayList<>();
        for (PartRequirement r : requirements) {
            if ("Not available".equals(r.availability())) {
                notPossible.add(r.appName() + ": not available on " + request.os());
            } else if (Boolean.TRUE.equals(r.requiresAppleSilicon())) {
                notPossible.add(r.appName() + ": needs an Apple silicon Mac");
            } else if (!"Browser".equals(r.availability())) {
                usable.add(r);
            }
        }
        BuildNeeds needs = needs(usable, recommended);
        List<String> notes = new ArrayList<>(List.of(
                "The parts data has no prices, so each part is the least powerful one that's enough for these apps,"
                        + " not necessarily the cheapest. Any part can be swapped in the PC builder."));
        if (request.onlyNewParts()) {
            notes.add("New parts only: CPUs and motherboards for platforms still sold new ("
                    + String.join(", ", CURRENT_SOCKETS) + ").");
        }
        List<PcBuildSuggestion> builds = new ArrayList<>();
        if (usable.isEmpty() && !notPossible.isEmpty()) {
            notes.add("None of these apps can run on a PC with " + request.os() + ", so there's nothing to build for.");
        } else {
            for (String brand : request.brand() == null ? BRANDS : List.of(request.brand())) {
                String failure = suggest(brand, needs, request, apps, builds);
                if (failure != null) {
                    notes.add(failure);
                }
            }
        }
        return new PcBuildRecommendation(request.os(), request.target(), needs, List.copyOf(builds),
                List.copyOf(notPossible), List.copyOf(notes));
    }

    // ------------------------------------------------------------------ what the apps need

    static BuildNeeds needs(List<PartRequirement> apps, boolean recommended) {
        List<String> why = new ArrayList<>();
        Integer cpu = highest(apps, r -> level(r.recCpuScore(), r.minCpuScore(), recommended), "CPU Mark", why);
        Integer cores = highest(apps, PartRequirement::minCpuCores, "CPU cores", why);
        Integer gpu = highest(apps, r -> level(r.recGpuScore(), r.minGpuScore(), recommended), "G3D Mark", why);
        BigDecimal vram = highestAmount(apps, r -> level(r.recVramGb(), r.minVramGb(), recommended), "GB of video memory", why);
        BigDecimal ram = highestAmount(apps, r -> level(r.recRamGb(), r.minRamGb(), recommended), "GB of RAM", why);
        BigDecimal floor = recommended ? DEFAULT_RAM_REC : DEFAULT_RAM_MIN;
        if (ram == null || ram.compareTo(floor) < 0) {
            if (ram != null) {
                why.removeIf(w -> w.contains(" GB of RAM: "));
            }
            why.add(PartChecks.plain(floor) + " GB of RAM: our default for a usable PC"
                    + (ram == null ? " (the apps don't say)" : " (the apps ask for " + PartChecks.plain(ram) + " GB)"));
            ram = floor;
        }
        BigDecimal storage = OS_STORAGE_GB;
        for (PartRequirement r : apps) {
            BigDecimal s = level(r.recStorageGb(), r.minStorageGb(), recommended);
            if (s != null) {
                storage = storage.add(s);
            }
        }
        BigDecimal storageFloor = recommended ? DEFAULT_STORAGE_REC : DEFAULT_STORAGE_MIN;
        if (storage.compareTo(storageFloor) < 0) {
            why.add(PartChecks.plain(storageFloor) + " GB of storage: our smallest drive for a usable PC (the apps and the"
                    + " operating system need " + PartChecks.plain(storage) + " GB)");
            storage = storageFloor;
        } else {
            why.add(PartChecks.plain(storage) + " GB of storage: the apps added up, plus " + PartChecks.plain(OS_STORAGE_GB)
                    + " GB for the operating system");
        }
        return new BuildNeeds(cpu, cores, gpu, vram, ram, storage, List.copyOf(why));
    }

    /** The recommended number when aiming for recommended and the app gives one; otherwise the minimum. */
    private static <T> T level(T rec, T min, boolean recommended) {
        return recommended && rec != null ? rec : min;
    }

    private static Integer highest(List<PartRequirement> apps, Function<PartRequirement, Integer> value, String what,
                                   List<String> why) {
        PartRequirement top = null;
        for (PartRequirement r : apps) {
            if (value.apply(r) != null && (top == null || value.apply(r) > value.apply(top))) {
                top = r;
            }
        }
        if (top == null) {
            return null;
        }
        why.add(value.apply(top) + " " + what + ": for " + top.appName());
        return value.apply(top);
    }

    private static BigDecimal highestAmount(List<PartRequirement> apps, Function<PartRequirement, BigDecimal> value,
                                            String what, List<String> why) {
        PartRequirement top = null;
        for (PartRequirement r : apps) {
            if (value.apply(r) != null && (top == null || value.apply(r).compareTo(value.apply(top)) > 0)) {
                top = r;
            }
        }
        if (top == null) {
            return null;
        }
        why.add(PartChecks.plain(value.apply(top)) + " " + what + ": for " + top.appName());
        return value.apply(top);
    }

    // ------------------------------------------------------------------ one build

    /** Adds a build for {@code brand} to {@code builds}, or returns why there can't be one. */
    private String suggest(String brand, BuildNeeds needs, PcBuildRecommendationRequest request, List<String> apps,
                           List<PcBuildSuggestion> builds) {
        Map<String, ComponentSummary> cpuScores = byId(componentDao.listComponents("cpu"));
        Map<String, ComponentSummary> gpuScores = byId(componentDao.listComponents("gpu"));
        boolean needsCard = needs.gpuScore() != null || needs.vramGb() != null;

        // CPU: fast enough, then the least powerful; built-in graphics first when no card is needed
        List<PcPart.Cpu> cpus = all("cpu", PcPart.Cpu.class).stream()
                .filter(c -> c.brand().equalsIgnoreCase(brand) && cpuScores.containsKey(c.componentId()))
                .filter(c -> !request.onlyNewParts() || CURRENT_SOCKETS.contains(c.socket()))
                .filter(c -> needs.cpuScore() == null || cpuScores.get(c.componentId()).score() >= needs.cpuScore())
                .filter(c -> needs.cpuCores() == null || cores(cpuScores.get(c.componentId())) >= needs.cpuCores())
                .sorted(Comparator.comparingInt((PcPart.Cpu c) -> needsCard || c.integratedGraphics() != null ? 0 : 1)
                        .thenComparingInt(c -> cpuScores.get(c.componentId()).score())
                        .thenComparingInt(PcPart.Cpu::tdpW))
                .toList();
        if (cpus.isEmpty()) {
            return "No " + brand + " CPU" + (request.onlyNewParts() ? " on a current platform" : "")
                    + " in the parts data is fast enough"
                    + (needs.cpuScore() == null ? "." : " (CPU Mark " + needs.cpuScore() + " or more).");
        }
        // The first CPU that the rest of the parts can be built around (e.g. an old CPU may have no board in the data)
        String firstFailure = null;
        for (PcPart.Cpu cpu : cpus.subList(0, Math.min(CPUS_TO_TRY, cpus.size()))) {
            String failure = complete(cpu, cpuScores.get(cpu.componentId()), gpuScores, needsCard, brand, needs,
                    request, apps, builds);
            if (failure == null) {
                return null;
            }
            firstFailure = firstFailure == null ? failure : firstFailure;
        }
        return "No " + brand + " build could be made: " + firstFailure;
    }

    /** Builds the rest of the PC around {@code cpu} and adds it to {@code builds}, or returns why it couldn't. */
    private String complete(PcPart.Cpu cpu, ComponentSummary cpuScore, Map<String, ComponentSummary> gpuScores,
                            boolean needsCard, String brand, BuildNeeds needs, PcBuildRecommendationRequest request,
                            List<String> apps, List<PcBuildSuggestion> builds) {
        List<SuggestedPart> chosen = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        String graphicsWords = !needsCard && cpu.integratedGraphics() != null ? " with built-in graphics" : "";
        chosen.add(new SuggestedPart("cpu", cpu, needs.cpuScore() == null
                ? "No app asks much of the CPU, so this is the least powerful " + brand + " CPU" + graphicsWords
                  + " that the other parts fit (CPU Mark " + cpuScore.score() + ")"
                : "The lowest-scoring " + brand + " CPU" + graphicsWords + " with a CPU Mark of at least "
                  + needs.cpuScore() + (needs.cpuCores() == null ? "" : " and " + needs.cpuCores() + "+ cores")
                  + " that the other parts fit (it scores " + cpuScore.score() + ")"));
        BuildChecks.Parts build = new BuildChecks.Parts(cpu, null, List.of(), null, null, null, null, List.of());

        // Graphics card: only when an app needs one, or the CPU can't show a picture on its own
        if (needsCard || cpu.integratedGraphics() == null) {
            List<PcPart.Gpu> gpus = all("gpu", PcPart.Gpu.class).stream()
                    .filter(g -> gpuScores.containsKey(g.componentId()))
                    .filter(g -> needs.gpuScore() == null || gpuScores.get(g.componentId()).score() >= needs.gpuScore())
                    .filter(g -> needs.vramGb() == null || vram(gpuScores.get(g.componentId())).compareTo(needs.vramGb()) >= 0)
                    .sorted(Comparator.comparingInt((PcPart.Gpu g) -> gpuScores.get(g.componentId()).score())
                            .thenComparingInt(g -> g.pcie8Pin() == null && g.pcie16Pin() == null ? 1 : 0)
                            .thenComparingInt(PcPart.Gpu::tdpW)
                            .thenComparing(g -> g.lengthMm() == null ? BigDecimal.valueOf(9999) : g.lengthMm()))
                    .toList();
            if (gpus.isEmpty()) {
                return "no graphics card in the parts data is enough for these apps"
                        + (needs.gpuScore() == null ? "." : " (G3D Mark " + needs.gpuScore() + " or more).");
            }
            PcPart.Gpu gpu = gpus.get(0);
            ComponentSummary g = gpuScores.get(gpu.componentId());
            chosen.add(new SuggestedPart("gpu", gpu, needsCard
                    ? "The lowest-scoring graphics card with a G3D Mark of at least " + (needs.gpuScore() == null ? 0 : needs.gpuScore())
                      + (needs.vramGb() == null ? "" : " and " + PartChecks.plain(needs.vramGb()) + " GB+ of video memory")
                      + " (it scores " + g.score() + ")"
                    : "The CPU has no built-in graphics, so the PC needs a card to show a picture: this is the least powerful one"));
            build = BuildServiceImpl.with(build, "gpu", gpu);
        } else {
            notes.add("No graphics card: the apps don't need one, and the CPU has built-in graphics ("
                    + cpu.integratedGraphics() + ").");
        }

        // Motherboard: takes the CPU (socket and chipset), Micro ATX first, with known SATA ports and enough RAM room
        PcPart.Motherboard board = pick(build, "motherboard", all("motherboard", PcPart.Motherboard.class).stream()
                .filter(b -> b.socket().equals(cpu.socket()))
                .sorted(Comparator.comparingInt((PcPart.Motherboard b) -> rank(BOARD_ORDER, b.boardSize()))
                        .thenComparingInt(b -> b.sataPorts() == null ? 1 : 0)
                        .thenComparingInt(b -> BigDecimal.valueOf(b.ramMaxGb()).compareTo(needs.ramGb()) >= 0 ? 0 : 1))
                .toList());
        if (board == null) {
            return "no motherboard in the parts data takes the " + cpu.name() + " without a problem.";
        }
        chosen.add(new SuggestedPart("motherboard", board, "Takes the " + cpu.name() + " (" + board.socket() + ", "
                + BuildChecks.chipsetName(board) + " chipset); " + board.boardSize() + " fits most cases"));
        build = BuildServiceImpl.with(build, "motherboard", board);

        // RAM: the board's type, the smallest kit that's enough, two sticks, a usual speed
        int usual = USUAL_SPEED.getOrDefault(board.ramType(), 0);
        PcPart.Ram ram = pick(build, "ram", all("ram", PcPart.Ram.class).stream()
                .filter(r -> r.ramType().equals(board.ramType()) && r.capacityGb().compareTo(needs.ramGb()) >= 0)
                .sorted(Comparator.comparing(PcPart.Ram::capacityGb)
                        .thenComparingInt(r -> r.sticks() == 2 ? 0 : 1)
                        .thenComparingInt(r -> Math.abs(r.speedMts() - usual)))
                .toList());
        if (ram == null) {
            return "no " + board.ramType() + " RAM kit in the parts data has " + PartChecks.plain(needs.ramGb())
                    + " GB and fits the " + board.name() + ".";
        }
        chosen.add(new SuggestedPart("ram", ram, "The smallest " + board.ramType() + " kit with at least "
                + PartChecks.plain(needs.ramGb()) + " GB (" + PartChecks.plain(ram.capacityGb()) + " GB)"));
        build = BuildServiceImpl.with(build, "ram", ram);

        // Storage: an SSD, M.2 first, the smallest that's enough
        PcPart.Storage drive = pick(build, "storage", all("storage", PcPart.Storage.class).stream()
                .filter(s -> BigDecimal.valueOf(s.capacityGb()).compareTo(needs.storageGb()) >= 0)
                .sorted(Comparator.comparingInt((PcPart.Storage s) -> "SSD".equals(s.storageType()) ? 0 : 1)
                        .thenComparingInt(s -> "M.2".equals(s.driveSize()) ? 0 : 1)
                        .thenComparingInt(PcPart.Storage::capacityGb))
                .toList());
        if (drive == null) {
            return "no drive in the parts data has " + PartChecks.plain(needs.storageGb()) + " GB.";
        }
        chosen.add(new SuggestedPart("storage", drive, "The smallest " + ("SSD".equals(drive.storageType()) ? "SSD" : "drive")
                + " with at least " + PartChecks.plain(needs.storageGb()) + " GB (" + drive.capacityGb() + " GB)"));
        build = BuildServiceImpl.with(build, "storage", drive);

        // Power supply: ATX first, enough watts with headroom, known connectors, the smallest that's enough
        int estimate = BuildChecks.powerEstimate(cpu, build.gpu());
        int wanted = BigDecimal.valueOf(estimate).multiply(BigDecimal.valueOf(BuildChecks.HEADROOM))
                .setScale(0, RoundingMode.CEILING).intValue();
        PcPart.Psu psu = pick(build, "psu", all("psu", PcPart.Psu.class).stream()
                .filter(p -> p.wattage() >= wanted)
                .sorted(Comparator.comparingInt((PcPart.Psu p) -> "ATX".equals(p.psuSize()) ? 0 : 1)
                        .thenComparingInt(p -> p.pcie8Pin() == null && p.pcie16Pin() == null ? 1 : 0)
                        .thenComparingInt(PcPart.Psu::wattage))
                .toList());
        if (psu == null) {
            return "no power supply in the parts data has " + wanted + " W and the right connectors.";
        }
        chosen.add(new SuggestedPart("psu", psu, "The build needs about " + estimate + " W; with 30% headroom that's "
                + wanted + " W, and this is the smallest " + psu.psuSize() + " power supply with enough (" + psu.wattage() + " W)"));
        build = BuildServiceImpl.with(build, "psu", psu);

        // Case: fits the board, card and power supply; no included power supply; a known cooler limit first
        PcPart.Case pcCase = pick(build, "case", all("case", PcPart.Case.class).stream()
                .filter(c -> c.includedPsuW() == null)
                .sorted(Comparator.comparingInt((PcPart.Case c) -> c.maxCoolerMm() == null ? 1 : 0)
                        .thenComparingInt(c -> c.maxGpuMm() == null ? 1 : 0))
                .toList());
        if (pcCase == null) {
            return "no case in the parts data fits these parts.";
        }
        chosen.add(new SuggestedPart("case", pcCase, "Fits the " + board.boardSize() + " board"
                + (build.gpu() == null ? "" : ", the graphics card") + " and the " + psu.psuSize() + " power supply"));
        build = BuildServiceImpl.with(build, "case", pcCase);

        // Cooler: air, fits the socket and the case; tower coolers (120 mm+) first, then the shortest
        PcPart.Cooler cooler = pick(build, "cooler", all("cooler", PcPart.Cooler.class).stream()
                .filter(c -> !c.waterCooled() && c.heightMm() != null)
                .sorted(Comparator.comparingInt((PcPart.Cooler c) -> c.heightMm().intValue() >= 120 ? 0 : 1)
                        .thenComparing(PcPart.Cooler::heightMm))
                .toList());
        if (cooler == null) {
            return "no air cooler in the parts data fits the " + cpu.name() + " and the case.";
        }
        chosen.add(new SuggestedPart("cooler", cooler, "An air cooler for " + cpu.socket() + " that fits under the case's "
                + PartChecks.plain(pcCase.maxCoolerMm()) + " mm limit"));
        build = BuildServiceImpl.with(build, "cooler", cooler);
        notes.add("The parts data doesn't rate how much heat a cooler can handle. Check this one is rated for at least "
                + cpu.tdpW() + " W (the CPU's TDP), or use the cooler that comes with the CPU if it has one.");

        // The finished build, through the same checks as the PC builder
        BuildRequest ids = new BuildRequest(cpu.partId(), board.partId(), List.of(ram.partId()),
                build.gpu() == null ? null : build.gpu().partId(), psu.partId(), pcCase.partId(), cooler.partId(),
                List.of(drive.partId()));
        BuildCheckResult check = buildService.check(ids);
        BuildSoftwareCheck software = softwareService.check(new BuildSoftwareRequest(ids.cpu(), ids.motherboard(),
                ids.ram(), ids.gpu(), ids.psu(), ids.pcCase(), ids.cooler(), ids.storage(), request.os(), apps));
        boolean recommended = request.target().equals("recommended");
        List<String> shortfalls = software.apps().stream()
                .filter(a -> !reachesTarget(a, recommended))
                .map(a -> a.appName() + ": " + a.verdict()
                        + (a.reasons().isEmpty() ? "" : " (" + String.join("; ", a.reasons()) + ")"))
                .toList();
        builds.add(new PcBuildSuggestion(brand, List.copyOf(chosen), check, software, shortfalls, List.copyOf(notes)));
        return null;
    }

    /**
     * The first candidate (they're in order of preference) whose checks with the parts already picked all pass. If
     * none passes them all, the first with no problems (only warnings or checks the data can't do); null if every one
     * has a problem. "Has graphics" is left out (a card may not be picked yet), and the M.2 check counts as passing,
     * since the data can't say how many M.2 slots a board has and almost every current board has one.
     */
    static <T extends PcPart> T pick(BuildChecks.Parts build, String type, List<T> candidates) {
        List<BuildCheck> before = BuildChecks.run(build);
        T fallback = null;
        for (T candidate : candidates) {
            List<BuildCheck> checks = new ArrayList<>(BuildChecks.run(BuildServiceImpl.with(build, type, candidate)));
            checks.removeAll(before);
            checks.removeIf(c -> c.check().equals("display") || c.check().equals("storage_m2"));
            String verdict = BuildChecks.verdict(checks);
            if (verdict.equals(BuildChecks.WORKS)) {
                return candidate;
            }
            if (verdict.equals(BuildChecks.CHECK_NOTES) && fallback == null) {
                fallback = candidate;
            }
        }
        return fallback;
    }

    /**
     * Whether the build gives this app what the target asks. For "recommended", a part whose requirement has no
     * recommended level counts when it meets the minimum (there's nothing more to meet).
     */
    static boolean reachesTarget(BuildAppCheck a, boolean recommended) {
        if (PartChecks.NOT_AVAILABLE.equals(a.verdict()) || PartChecks.RUNS_IN_BROWSER.equals(a.verdict())) {
            return true;
        }
        return part(a.cpu().verdict(), a.cpu().recScore() == null, recommended)
                && part(a.gpu().verdict(), a.gpu().recScore() == null && a.gpu().recVramGb() == null, recommended)
                && part(a.ram().verdict(), a.ram().recGb() == null, recommended)
                && part(a.storage().verdict(), a.storage().recGb() == null, recommended);
    }

    /** One part of an app check reaches the target ("minimum" or "recommended"); see {@link #reachesTarget}. */
    static boolean part(String verdict, boolean noRecommendedLevel, boolean recommended) {
        return switch (verdict) {
            case PartChecks.MEETS_RECOMMENDED, PartChecks.NO_REQUIREMENT -> true;
            case PartChecks.MEETS_MINIMUM -> !recommended || noRecommendedLevel;
            default -> false;
        };
    }

    private <T extends PcPart> List<T> all(String type, Class<T> kind) {
        return parts.searchParts(type, List.of()).stream().map(kind::cast).toList();
    }

    private static Map<String, ComponentSummary> byId(List<ComponentSummary> components) {
        return components.stream().collect(Collectors.toMap(ComponentSummary::componentId, c -> c, (a, b) -> a));
    }

    private static int cores(ComponentSummary cpu) {
        return cpu.cores() == null ? 0 : cpu.cores();
    }

    private static BigDecimal vram(ComponentSummary gpu) {
        return gpu.vramGb() == null ? BigDecimal.ZERO : gpu.vramGb();
    }

    private static int rank(List<String> order, String value) {
        int i = order.indexOf(value);
        return i < 0 ? order.size() : i;
    }
}
