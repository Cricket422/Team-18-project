package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.PartUpgrade;
import com.groupproject.hardwareapi.dto.UpgradeAdvice;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.ComputerParts;
import com.groupproject.hardwareapi.model.PartRequirement;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out whether a computer's CPU and GPU fall short for an app and, if they can be swapped, suggests parts.
 *
 * <p>Suggestions are ordered from the least powerful part that's enough upwards (no point overbuying), and are
 * limited to what can physically go in: no GPU suggestions when graphics are built in, desktop graphics cards only,
 * and for socketed Intel CPUs only the generations the socket accepts (read from the computer's upgrade note,
 * e.g. "Socketed: LGA1151 (Intel 8th–9th gen)").
 */
@Service
public class UpgradeServiceImpl implements UpgradeService {

    public static final String YES = "Yes";
    public static final String POSSIBLY = "Possibly";
    public static final String NO = "No";
    public static final String NOT_NEEDED = "Not needed";

    /** "8th–9th gen" (en dash or hyphen) in a CPU upgrade note */
    private static final Pattern GENERATION_RANGE = Pattern.compile("(\\d+)(?:st|nd|rd|th)\\s*[–-]\\s*(\\d+)(?:st|nd|rd|th) gen");
    /** Intel Core model numbers: "i5-8500T" -> 8500 + "T", "i7-12700K" -> 12700 + "K" */
    private static final Pattern INTEL_CORE_MODEL = Pattern.compile("\\bi[3579]-(\\d{4,5})([A-Za-z]*)");

    private final ComponentDao componentDao;
    private final CatalogueDao catalogueDao;

    public UpgradeServiceImpl(ComponentDao componentDao, CatalogueDao catalogueDao) {
        this.componentDao = componentDao;
        this.catalogueDao = catalogueDao;
    }

    @Override
    public UpgradeAdvice advise(String computerId, String appName, String target, int limit) {
        ComputerParts pc = componentDao.findComputerParts(computerId)
                .orElseThrow(() -> new NotFoundException("No computer with id '" + computerId + "'"));
        String app = appName.trim();
        PartRequirement r = componentDao.findPartRequirements(pc.os(), List.of(app)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("No app called '" + app
                        + "'. Use the exact names from GET /api/applications."));

        CompatibilityResult today = catalogueDao.findCompatibility(computerId, app).orElse(null);
        String currentVerdict = today == null ? null : today.verdict();
        List<CompatibilityIssue> otherIssues = today == null ? List.of() : today.issues().stream()
                .filter(i -> !"cpu".equals(i.component()) && !"gpu".equals(i.component()))
                .toList();
        String name = pc.brand() + " " + pc.model();

        if ("Not available".equals(r.availability())) {
            return new UpgradeAdvice(computerId, name, r.appName(), pc.os(), target, currentVerdict,
                    r.appName() + " has no version for " + pc.os() + ", so upgrading parts won't help.",
                    List.of(), otherIssues);
        }
        if ("Browser".equals(r.availability())) {
            return new UpgradeAdvice(computerId, name, r.appName(), pc.os(), target, currentVerdict,
                    r.appName() + " runs in the web browser on " + pc.os() + ", so no part upgrade is needed.",
                    List.of(), otherIssues);
        }
        boolean recommended = "recommended".equals(target);
        List<PartUpgrade> parts = List.of(cpuAdvice(pc, r, recommended, limit), gpuAdvice(pc, r, recommended, limit));
        return new UpgradeAdvice(computerId, name, r.appName(), pc.os(), target, currentVerdict, null, parts, otherIssues);
    }

    // ------------------------------------------------------------------ CPU

    private PartUpgrade cpuAdvice(ComputerParts pc, PartRequirement r, boolean recommended, int limit) {
        Integer needScore = recommended ? first(r.recCpuScore(), r.minCpuScore()) : r.minCpuScore();
        Integer needCores = r.minCpuCores();
        String requirement = recommended && r.recCpuText() != null ? r.recCpuText() : r.minCpuText();
        boolean scoreLow = needScore != null && (pc.cpuMark() == null || pc.cpuMark() < needScore);
        boolean coresLow = needCores != null && pc.cpuCores() != null && pc.cpuCores() < needCores;
        if (!scoreLow && !coresLow) {
            return new PartUpgrade("cpu", pc.cpuName(), pc.cpuMark(), null, needScore, null, requirement,
                    false, NOT_NEEDED, pc.cpuUpgrade(), List.of());
        }
        String possible = cpuUpgradePossible(pc.cpuUpgrade());
        List<ComponentSummary> suggestions = List.of();
        if (!NO.equals(possible) && "desktop".equals(pc.formFactor())) {
            int minScore = Math.max(needScore == null ? 0 : needScore, pc.cpuMark() == null ? 0 : pc.cpuMark() + 1);
            suggestions = componentDao.findUpgradeCandidates("cpu", List.of("Desktop"), minScore, null, brandOf(pc.cpuName()))
                    .stream()
                    .filter(c -> needCores == null || (c.cores() != null && c.cores() >= needCores))
                    .filter(c -> fitsSocket(c.name(), pc.cpuUpgrade()))
                    .limit(limit)
                    .toList();
        }
        return new PartUpgrade("cpu", pc.cpuName(), pc.cpuMark(), null, needScore, null, requirement,
                true, possible, pc.cpuUpgrade(), suggestions);
    }

    /** Soldered = No; socketed = Possibly (the socket limits which CPUs fit); anything else = Unknown. */
    static String cpuUpgradePossible(String note) {
        if (note == null) return "Unknown";
        String n = note.toLowerCase();
        if (n.contains("not upgradeable") || n.startsWith("soldered")) return NO;
        if (n.startsWith("socketed")) return POSSIBLY;
        return "Unknown";
    }

    /**
     * True if a CPU fits a socket described like "Socketed: LGA1151 (Intel 8th–9th gen, 35 W T-series)".
     * Notes without a generation range can't be checked, so every CPU is kept and the note is shown instead.
     */
    static boolean fitsSocket(String cpuName, String upgradeNote) {
        if (upgradeNote == null) return true;
        Matcher range = GENERATION_RANGE.matcher(upgradeNote);
        if (!range.find()) return true;
        Matcher model = INTEL_CORE_MODEL.matcher(cpuName);
        if (!model.find()) return false;                  // not an Intel Core model: can't confirm it fits
        String digits = model.group(1);
        int generation = Integer.parseInt(digits.length() == 5 ? digits.substring(0, 2) : digits.substring(0, 1));
        boolean inRange = generation >= Integer.parseInt(range.group(1)) && generation <= Integer.parseInt(range.group(2));
        boolean tSeriesOnly = upgradeNote.contains("T-series");
        return inRange && (!tSeriesOnly || model.group(2).toUpperCase().contains("T"));
    }

    private static String brandOf(String cpuName) {
        String n = cpuName == null ? "" : cpuName.toLowerCase();
        if (n.startsWith("intel")) return "Intel";
        if (n.startsWith("amd")) return "AMD";
        return null;
    }

    // ------------------------------------------------------------------ GPU

    private PartUpgrade gpuAdvice(ComputerParts pc, PartRequirement r, boolean recommended, int limit) {
        Integer needScore = recommended ? first(r.recGpuScore(), r.minGpuScore()) : r.minGpuScore();
        boolean useRecommendedVram = recommended && r.recVramGb() != null;
        BigDecimal needVram = useRecommendedVram ? r.recVramGb() : r.minVramGb();
        Boolean sharedOk = useRecommendedVram ? r.recVramSharedOk() : r.minVramSharedOk();
        String requirement = recommended && r.recGpuText() != null ? r.recGpuText() : r.minGpuText();

        boolean integrated = pc.vramGb() == null;
        boolean scoreLow = needScore != null && (pc.g3dMark() == null || pc.g3dMark() < needScore);
        boolean vramLow = needVram != null
                && (integrated ? !Boolean.TRUE.equals(sharedOk) : pc.vramGb().compareTo(needVram) < 0);
        if (!scoreLow && !vramLow) {
            return new PartUpgrade("gpu", pc.gpuName(), pc.g3dMark(), pc.vramGb(), needScore, needVram, requirement,
                    false, NOT_NEEDED, pc.gpuUpgrade(), List.of());
        }
        String possible = gpuUpgradePossible(pc.gpuUpgrade());
        List<ComponentSummary> suggestions = List.of();
        if (!NO.equals(possible)) {
            List<String> segments = new ArrayList<>(List.of("Discrete"));
            if (Boolean.TRUE.equals(r.requiresCertifiedGpu())) segments.add("Workstation");
            // never suggest a card slower than what's there now, even when only video memory is short
            int minScore = Math.max(needScore == null ? 0 : needScore, pc.g3dMark() == null ? 0 : pc.g3dMark() + 1);
            suggestions = componentDao.findUpgradeCandidates("gpu", segments, minScore, needVram, null).stream()
                    .limit(limit)
                    .toList();
        }
        return new PartUpgrade("gpu", pc.gpuName(), pc.g3dMark(), pc.vramGb(), needScore, needVram, requirement,
                true, possible, pc.gpuUpgrade(), suggestions);
    }

    /** Built in = No; a full-height slot = Yes; low-profile or riser-only = Possibly (the card must also fit). */
    static String gpuUpgradePossible(String note) {
        if (note == null) return "Unknown";
        String n = note.toLowerCase();
        if (n.contains("not upgradeable") || n.startsWith("built in")) return NO;
        if (n.startsWith("full-height")) return YES;
        return POSSIBLY;
    }

    private static <T> T first(T a, T b) {
        return a != null ? a : b;
    }
}
