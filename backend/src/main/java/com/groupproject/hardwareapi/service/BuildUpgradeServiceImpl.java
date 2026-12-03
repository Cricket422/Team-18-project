package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dao.PcPartDao;
import com.groupproject.hardwareapi.dto.BuildAppCheck;
import com.groupproject.hardwareapi.dto.BuildCheck;
import com.groupproject.hardwareapi.dto.BuildPartUpgrade;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.BuildUpgradeAdvice;
import com.groupproject.hardwareapi.dto.BuildUpgradeOption;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.PartRequirement;
import com.groupproject.hardwareapi.service.BuildSoftwareChecks.Graphics;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What to upgrade in a PC build so it runs one app: the same idea as the upgrade suggestions for catalogue computers
 * (the least powerful part that's enough first, so users don't overbuy), but every suggestion must also fit the rest
 * of the build. A faster CPU has to take the motherboard and cooler, a graphics card has to fit the case and be
 * powered by the power supply, and RAM has to suit the board. RAM and storage can also be added to what's there.
 */
@Service
public class BuildUpgradeServiceImpl implements BuildUpgradeService {

    private final BuildService buildService;
    private final PcPartDao parts;
    private final ComponentDao componentDao;
    private final CatalogueDao catalogueDao;

    public BuildUpgradeServiceImpl(BuildService buildService, PcPartDao parts, ComponentDao componentDao,
                                   CatalogueDao catalogueDao) {
        this.buildService = buildService;
        this.parts = parts;
        this.componentDao = componentDao;
        this.catalogueDao = catalogueDao;
    }

    static final Map<String, String> IN_A_SENTENCE = Map.of("cpu", "CPU", "gpu", "graphics card", "ram", "RAM",
            "storage", "storage");

    /** The build checks each part's upgrades must pass: a suggestion never leaves one of these a problem. */
    static final Map<String, List<String>> CHECKS_FOR = Map.of(
            "cpu", List.of("cpu_socket", "cooler_socket", "psu_wattage"),
            "gpu", List.of("gpu_length", "psu_wattage", "psu_connectors", "display"),
            "ram", List.of("ram_type", "ram_slots", "ram_max"),
            "storage", List.of("storage_sata"));

    /** Everything one request needs: the requirement, the benchmarks and the build. */
    private record Context(PartRequirement req, boolean recommended, int limit, Map<String, ComponentSummary> cpus,
                           Map<String, ComponentSummary> gpus) { }

    @Override
    public BuildUpgradeAdvice advise(BuildRequest buildRequest, String app, String os, String target, int limit) {
        if (buildRequest.cpu() == null || buildRequest.cpu().isBlank()) {
            throw new InvalidFieldException("cpu", "choose a CPU to get upgrade suggestions");
        }
        BuildChecks.Parts build = buildService.lookUp(buildRequest);
        List<String> apps = AppNames.clean(catalogueDao, List.of(app));
        if (apps.isEmpty()) {
            throw new InvalidFieldException("app", "choose an app");
        }
        PartRequirement req = componentDao.findPartRequirements(os, apps).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("No requirements for " + app + " on " + os));
        Context ctx = new Context(req, target.equals("recommended"), limit, byId(componentDao.listComponents("cpu")),
                byId(componentDao.listComponents("gpu")));
        BuildAppCheck now = check(ctx, build);

        if (PartChecks.NOT_AVAILABLE.equals(now.verdict()) || PartChecks.RUNS_IN_BROWSER.equals(now.verdict())) {
            String why = PartChecks.NOT_AVAILABLE.equals(now.verdict())
                    ? req.appName() + " isn't available on " + os + ", so no upgrade will help."
                    : req.appName() + " runs in a web browser on " + os + ", so it doesn't need any upgrade.";
            return new BuildUpgradeAdvice(req.appName(), os, target, now.verdict(), List.of(), why);
        }
        List<BuildPartUpgrade> advice = List.of(cpu(ctx, build, now), gpu(ctx, build, now), ram(ctx, build, now),
                storage(ctx, build, now));
        List<String> toUpgrade = advice.stream().filter(BuildPartUpgrade::upgradeNeeded)
                .map(p -> IN_A_SENTENCE.get(p.slot())).toList();
        String level = ctx.recommended() ? "recommended" : "minimum";
        List<String> noFigure = ctx.recommended() ? partsWithNoRecommendedFigure(now) : List.of();
        String message;
        if (!toUpgrade.isEmpty()) {
            message = "To meet " + req.appName() + "'s " + level + " spec, upgrade the " + and(toUpgrade) + ".";
        } else if (!noFigure.isEmpty()) {
            // Don't claim the recommended spec is met for a part the app gives no recommended figure for: the
            // software check rates that part "Meets minimum", and the two must agree
            message = "This build meets everything " + req.appName() + " recommends. It doesn't list a recommended "
                    + and(noFigure) + ", so " + (noFigure.size() == 1 ? "that is" : "those are")
                    + " checked against the minimum, which this build meets: no upgrade needed.";
        } else {
            message = "This build already meets " + req.appName() + "'s " + level + " spec: no upgrade needed.";
        }
        return new BuildUpgradeAdvice(req.appName(), os, target, now.verdict(), advice, message);
    }

    // ------------------------------------------------------------------ each part

    private BuildPartUpgrade cpu(Context ctx, BuildChecks.Parts build, BuildAppCheck now) {
        PartRequirement r = ctx.req();
        Integer score = level(r.recCpuScore(), r.minCpuScore(), ctx.recommended());
        String needs = join(score == null ? null : "CPU Mark " + score + "+",
                r.minCpuCores() == null ? null : r.minCpuCores() + "+ cores");
        if (reaches(ctx, now.cpu().verdict(), now.cpu().recScore() == null)) {
            return notNeeded("cpu", now.cpu().verdict(), needs);
        }
        if (score == null) {   // e.g. a requirement naming a family ("Core i5"), which no score can settle
            return new BuildPartUpgrade("cpu", now.cpu().verdict(), needs, true, List.of(),
                    "This can't be settled by a score: " + String.join("; ", now.cpu().reasons()));
        }
        List<PcPart.Cpu> candidates = all("cpu", PcPart.Cpu.class).stream()
                .filter(c -> ctx.cpus().containsKey(c.componentId()) && !c.partId().equals(build.cpu().partId()))
                .filter(c -> ctx.cpus().get(c.componentId()).score() >= score)
                .filter(c -> r.minCpuCores() == null || cores(ctx.cpus().get(c.componentId())) >= r.minCpuCores())
                .sorted(Comparator.comparingInt((PcPart.Cpu c) -> ctx.cpus().get(c.componentId()).score())
                        .thenComparingInt(PcPart.Cpu::tdpW))
                .toList();
        return options(ctx, build, now, "cpu", "CPU", "replace", candidates,
                c -> BuildServiceImpl.with(build, "cpu", c),
                a -> reaches(ctx, a.cpu().verdict(), a.cpu().recScore() == null),
                c -> "CPU Mark " + ctx.cpus().get(c.componentId()).score() + " (needs " + score + ")"
                        + (build.motherboard() == null ? "" : "; fits your " + build.motherboard().socket() + " board"));
    }

    private BuildPartUpgrade gpu(Context ctx, BuildChecks.Parts build, BuildAppCheck now) {
        PartRequirement r = ctx.req();
        Integer score = level(r.recGpuScore(), r.minGpuScore(), ctx.recommended());
        BigDecimal vram = level(r.recVramGb(), r.minVramGb(), ctx.recommended());
        String needs = join(score == null ? null : "G3D Mark " + score + "+",
                vram == null ? null : PartChecks.plain(vram) + " GB+ of video memory");
        boolean noRec = now.gpu().recScore() == null && now.gpu().recVramGb() == null;
        if (reaches(ctx, now.gpu().verdict(), noRec)) {
            return notNeeded("gpu", now.gpu().verdict(), needs);
        }
        List<PcPart.Gpu> candidates = all("gpu", PcPart.Gpu.class).stream()
                .filter(g -> ctx.gpus().containsKey(g.componentId())
                        && (build.gpu() == null || !g.partId().equals(build.gpu().partId())))
                .filter(g -> score == null || ctx.gpus().get(g.componentId()).score() >= score)
                .filter(g -> vram == null || vram(ctx.gpus().get(g.componentId())).compareTo(vram) >= 0)
                .sorted(Comparator.comparingInt((PcPart.Gpu g) -> ctx.gpus().get(g.componentId()).score())
                        .thenComparingInt(g -> g.pcie8Pin() == null && g.pcie16Pin() == null ? 1 : 0)
                        .thenComparingInt(PcPart.Gpu::tdpW))
                .toList();
        return options(ctx, build, now, "gpu", "graphics card", build.gpu() == null ? "add" : "replace", candidates,
                g -> BuildServiceImpl.with(build, "gpu", g),
                a -> reaches(ctx, a.gpu().verdict(), a.gpu().recScore() == null && a.gpu().recVramGb() == null),
                g -> "G3D Mark " + ctx.gpus().get(g.componentId()).score()
                        + (score == null ? "" : " (needs " + score + ")")
                        + (vram == null ? "" : ", " + PartChecks.plain(vram(ctx.gpus().get(g.componentId()))) + " GB")
                        + (build.psu() == null && build.pcCase() == null ? "" : "; fits your "
                           + and(Stream.of(build.pcCase() == null ? null : "case",
                                           build.psu() == null ? null : "power supply").filter(x -> x != null).toList())));
    }

    private BuildPartUpgrade ram(Context ctx, BuildChecks.Parts build, BuildAppCheck now) {
        PartRequirement r = ctx.req();
        BigDecimal need = level(r.recRamGb(), r.minRamGb(), ctx.recommended());
        String needs = need == null ? null : PartChecks.plain(need) + " GB";
        if (reaches(ctx, now.ram().verdict(), now.ram().recGb() == null)) {
            return notNeeded("ram", now.ram().verdict(), needs);
        }
        BigDecimal have = now.ram().haveGb() == null ? BigDecimal.ZERO : now.ram().haveGb();
        String type = build.motherboard() != null ? build.motherboard().ramType()
                : build.ram().isEmpty() ? null : build.ram().get(0).ramType();
        if (type == null) {   // no board and no RAM yet: the RAM type depends on the board
            return new BuildPartUpgrade("ram", now.ram().verdict(), needs, true, List.of(),
                    "Choose a motherboard first: which RAM fits depends on it.");
        }
        List<BuildUpgradeOption> found = new ArrayList<>();

        // Keeping the RAM there is and adding one more of the same kit is the least wasteful, when it's enough
        if (!build.ram().isEmpty() && build.ram().stream().allMatch(k -> k.partId().equals(build.ram().get(0).partId()))) {
            PcPart.Ram kit = build.ram().get(0);
            List<PcPart.Ram> more = new ArrayList<>(build.ram());
            more.add(kit);
            BuildChecks.Parts after = with(build, more);
            BuildUpgradeOption option = option(ctx, build, after, "add", kit,
                    a -> reaches(ctx, a.ram().verdict(), a.ram().recGb() == null),
                    "Add another of the kit you have, keeping your RAM: "
                            + PartChecks.plain(have.add(kit.capacityGb())) + " GB in all");
            if (option != null) {
                found.add(option);
            }
        }
        int usual = BuildRecommendationServiceImpl.USUAL_SPEED.getOrDefault(type, 0);
        List<PcPart.Ram> kits = all("ram", PcPart.Ram.class).stream()
                .filter(k -> k.ramType().equals(type) && (need == null || k.capacityGb().compareTo(need) >= 0))
                .sorted(Comparator.comparing(PcPart.Ram::capacityGb)
                        .thenComparingInt(k -> k.sticks() == 2 ? 0 : 1)
                        .thenComparingInt(k -> Math.abs(k.speedMts() - usual)))
                .toList();
        for (PcPart.Ram kit : kits) {
            if (found.size() >= ctx.limit()) {
                break;
            }
            BuildUpgradeOption option = option(ctx, build, BuildServiceImpl.with(build, "ram", kit), "replace", kit,
                    a -> reaches(ctx, a.ram().verdict(), a.ram().recGb() == null),
                    PartChecks.plain(kit.capacityGb()) + " GB " + kit.ramType() + " in place of your RAM"
                            + (need == null ? "" : " (needs " + PartChecks.plain(need) + " GB)"));
            if (option != null) {
                found.add(option);
            }
        }
        return new BuildPartUpgrade("ram", now.ram().verdict(), needs, true, List.copyOf(found), found.isEmpty()
                ? "No RAM in the parts data is enough and fits " + (build.motherboard() == null ? "the build."
                        : "your " + build.motherboard().name() + ".") : null);
    }

    private BuildPartUpgrade storage(Context ctx, BuildChecks.Parts build, BuildAppCheck now) {
        PartRequirement r = ctx.req();
        BigDecimal need = level(r.recStorageGb(), r.minStorageGb(), ctx.recommended());
        String needs = need == null ? null : PartChecks.plain(need) + " GB free for the app";
        if (reaches(ctx, now.storage().verdict(), now.storage().recGb() == null)) {
            return notNeeded("storage", now.storage().verdict(), needs);
        }
        BigDecimal have = now.storage().haveGb() == null ? BigDecimal.ZERO : now.storage().haveGb();
        BigDecimal more = need == null ? BigDecimal.ZERO : need.subtract(have);
        List<PcPart.Storage> drives = all("storage", PcPart.Storage.class).stream()
                .filter(d -> BigDecimal.valueOf(d.capacityGb()).compareTo(more) >= 0)
                .sorted(Comparator.comparingInt((PcPart.Storage d) -> "SSD".equals(d.storageType()) ? 0 : 1)
                        .thenComparingInt(PcPart.Storage::capacityGb))
                .toList();
        return options(ctx, build, now, "storage", "drive", "add", drives,
                d -> {
                    List<PcPart.Storage> all = new ArrayList<>(build.storage());
                    all.add(d);
                    return new BuildChecks.Parts(build.cpu(), build.motherboard(), build.ram(), build.gpu(),
                            build.psu(), build.pcCase(), build.cooler(), all);
                },
                a -> reaches(ctx, a.storage().verdict(), a.storage().recGb() == null),
                d -> "Add a " + d.capacityGb() + " GB " + d.storageType() + ", keeping your drives: "
                        + PartChecks.plain(have.add(BigDecimal.valueOf(d.capacityGb()))) + " GB in all");
    }

    // ------------------------------------------------------------------ shared

    /** The first {@code limit} candidates (already in order of preference) that fit the build and fix the part. */
    private <T extends PcPart> BuildPartUpgrade options(Context ctx, BuildChecks.Parts build, BuildAppCheck now,
                                                        String slot, String what, String action, List<T> candidates,
                                                        Function<T, BuildChecks.Parts> apply,
                                                        java.util.function.Predicate<BuildAppCheck> fixes,
                                                        Function<T, String> why) {
        AppPartCheckView part = view(now, slot);
        List<BuildUpgradeOption> found = new ArrayList<>();
        java.util.Set<String> models = new java.util.HashSet<>();   // one card per graphics chip, one CPU per model
        String blocker = null;
        boolean blockerIsNear = false;
        for (T candidate : candidates) {
            if (found.size() >= ctx.limit()) {
                break;
            }
            String model = benchmarkId(candidate);
            if (model != null && models.contains(model)) {
                continue;
            }
            BuildChecks.Parts after = apply.apply(candidate);
            List<BuildCheck> problems = problems(slot, build, after);
            if (!problems.isEmpty()) {
                // say why with the nearest miss: for a CPU, one that at least fits the board's socket
                boolean near = !(candidate instanceof PcPart.Cpu c) || build.motherboard() == null
                        || c.socket().equals(build.motherboard().socket());
                if (blocker == null || (near && !blockerIsNear)) {
                    blocker = problems.get(0).message();
                    blockerIsNear = near;
                }
                continue;
            }
            BuildUpgradeOption option = option(ctx, build, after, action, candidate, fixes, why.apply(candidate));
            if (option != null) {
                found.add(option);
                if (model != null) {
                    models.add(model);
                }
            }
        }
        String note = null;
        if (found.isEmpty()) {
            note = candidates.isEmpty() ? "No " + what + " in the parts data is enough for " + ctx.req().appName() + "."
                    : "Every " + what + " that's enough clashes with the rest of the build. For example: " + blocker;
        } else if (slot.equals("gpu") && part.verdict().equals(PartChecks.CANT_TELL)) {
            note = "The CPU's built-in graphics have no benchmark, so it can't be told if they're enough; "
                    + "these cards certainly are.";
        }
        return new BuildPartUpgrade(slot, part.verdict(), needsFor(ctx, slot), true, List.copyOf(found), note);
    }

    /** The option if the change fixes the part and leaves no problems around it; null otherwise. */
    private BuildUpgradeOption option(Context ctx, BuildChecks.Parts build, BuildChecks.Parts after, String action,
                                      PcPart part, java.util.function.Predicate<BuildAppCheck> fixes, String why) {
        if (!problems(part.partType(), build, after).isEmpty()) {
            return null;
        }
        List<BuildCheck> added = newChecks(build, after);
        BuildAppCheck result = check(ctx, after);
        if (!fixes.test(result)) {
            return null;
        }
        List<BuildCheck> notes = added.stream().filter(c -> !BuildChecks.OK.equals(c.status())).toList();
        return new BuildUpgradeOption(action, part, why, result.verdict(), notes);
    }

    /**
     * Problems after the change: any new one, or any left in the checks for that part (so, say, adding another RAM
     * kit is never suggested when the RAM there already doesn't suit the board).
     */
    private static List<BuildCheck> problems(String slot, BuildChecks.Parts before, BuildChecks.Parts after) {
        List<String> own = CHECKS_FOR.getOrDefault(slot, List.of());
        List<BuildCheck> added = newChecks(before, after);
        return BuildChecks.run(after).stream()
                .filter(c -> BuildChecks.PROBLEM.equals(c.status()))
                .filter(c -> added.contains(c) || own.contains(c.check()))
                .toList();
    }

    private static String benchmarkId(PcPart part) {
        return part instanceof PcPart.Cpu c ? c.componentId() : part instanceof PcPart.Gpu g ? g.componentId() : null;
    }

    /** Checks the change brings: in {@code after} but not {@code before} ("has graphics" aside, as in the search). */
    private static List<BuildCheck> newChecks(BuildChecks.Parts before, BuildChecks.Parts after) {
        List<BuildCheck> checks = new ArrayList<>(BuildChecks.run(after));
        checks.removeAll(BuildChecks.run(before));
        checks.removeIf(c -> c.check().equals("display") && !BuildChecks.PROBLEM.equals(c.status()));
        return checks;
    }

    /** The app checked on these parts, as POST /api/pc-builds/software does. */
    private BuildAppCheck check(Context ctx, BuildChecks.Parts p) {
        ComponentSummary cpu = benchmark(ctx.cpus(), p.cpu().componentId());
        ComponentSummary card = p.gpu() == null ? null : benchmark(ctx.gpus(), p.gpu().componentId());
        Graphics graphics = BuildSoftwareServiceImpl.graphics(componentDao, p.cpu(), cpu, card, p.gpu());
        BigDecimal ram = p.ram().isEmpty() ? null
                : p.ram().stream().map(PcPart.Ram::capacityGb).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal storage = p.storage().isEmpty() ? null
                : BigDecimal.valueOf(p.storage().stream().mapToLong(PcPart.Storage::capacityGb).sum());
        return BuildSoftwareChecks.check(ctx.req(), cpu, graphics, ram, storage);
    }

    private ComponentSummary benchmark(Map<String, ComponentSummary> active, String componentId) {
        ComponentSummary c = active.get(componentId);
        return c != null ? c : componentDao.findComponent(componentId)   // a retired benchmark (old saved build)
                .orElseThrow(() -> new IllegalStateException("PC part linked to unknown component " + componentId));
    }

    private static boolean reaches(Context ctx, String verdict, boolean noRecommendedLevel) {
        return BuildRecommendationServiceImpl.part(verdict, noRecommendedLevel, ctx.recommended());
    }

    private record AppPartCheckView(String verdict) { }

    private static AppPartCheckView view(BuildAppCheck a, String slot) {
        return new AppPartCheckView(switch (slot) {
            case "cpu" -> a.cpu().verdict();
            case "gpu" -> a.gpu().verdict();
            case "ram" -> a.ram().verdict();
            default -> a.storage().verdict();
        });
    }

    private static String needsFor(Context ctx, String slot) {
        PartRequirement r = ctx.req();
        boolean rec = ctx.recommended();
        return switch (slot) {
            case "cpu" -> join(level(r.recCpuScore(), r.minCpuScore(), rec) == null ? null
                    : "CPU Mark " + level(r.recCpuScore(), r.minCpuScore(), rec) + "+",
                    r.minCpuCores() == null ? null : r.minCpuCores() + "+ cores");
            case "gpu" -> join(level(r.recGpuScore(), r.minGpuScore(), rec) == null ? null
                    : "G3D Mark " + level(r.recGpuScore(), r.minGpuScore(), rec) + "+",
                    level(r.recVramGb(), r.minVramGb(), rec) == null ? null
                    : PartChecks.plain(level(r.recVramGb(), r.minVramGb(), rec)) + " GB+ of video memory");
            default -> {
                BigDecimal n = level(r.recStorageGb(), r.minStorageGb(), rec);
                yield n == null ? null : PartChecks.plain(n) + " GB free for the app";
            }
        };
    }

    private static BuildPartUpgrade notNeeded(String slot, String verdict, String needs) {
        return new BuildPartUpgrade(slot, verdict, needs, false, List.of(), null);
    }

    private static BuildChecks.Parts with(BuildChecks.Parts b, List<PcPart.Ram> ram) {
        return new BuildChecks.Parts(b.cpu(), b.motherboard(), ram, b.gpu(), b.psu(), b.pcCase(), b.cooler(),
                b.storage());
    }

    private static <T> T level(T rec, T min, boolean recommended) {
        return recommended && rec != null ? rec : min;
    }

    private static String join(String a, String b) {
        String s = Stream.of(a, b).filter(x -> x != null).collect(Collectors.joining(", "));
        return s.isEmpty() ? null : s;
    }

    /** The parts rated "Meets minimum" only because the app gives no recommended figure for them, in a sentence. */
    private static List<String> partsWithNoRecommendedFigure(BuildAppCheck now) {
        List<String> parts = new ArrayList<>();
        if (onlyMinimum(now.cpu().verdict(), now.cpu().recScore() == null)) {
            parts.add(IN_A_SENTENCE.get("cpu"));
        }
        if (onlyMinimum(now.gpu().verdict(), now.gpu().recScore() == null && now.gpu().recVramGb() == null)) {
            parts.add(IN_A_SENTENCE.get("gpu"));
        }
        if (onlyMinimum(now.ram().verdict(), now.ram().recGb() == null)) {
            parts.add(IN_A_SENTENCE.get("ram"));
        }
        if (onlyMinimum(now.storage().verdict(), now.storage().recGb() == null)) {
            parts.add(IN_A_SENTENCE.get("storage"));
        }
        return parts;
    }

    private static boolean onlyMinimum(String verdict, boolean noRecommendedFigure) {
        return noRecommendedFigure && PartChecks.MEETS_MINIMUM.equals(verdict);
    }

    private static String and(List<String> items) {
        if (items.size() <= 1) {
            return String.join("", items);
        }
        return String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.get(items.size() - 1);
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
}
