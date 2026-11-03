package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AppPartCheck;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.PartRequirement;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Judges one CPU or GPU against one app's requirement for that part.
 *
 * <p>These are the pipeline's whole-computer rules (validation/run_verdicts_v2.py, verdict_items) cut down to what
 * a single part can show: CPU Mark, core count and Apple silicon for CPUs; G3D Mark, video memory and the
 * certified-GPU note for GPUs. Things a bare part can't show (AVX2, clock speed, DirectX level...) are listed as
 * "not checked" rather than guessed.
 */
public final class PartChecks {

    public static final String MEETS_RECOMMENDED = "Meets recommended";
    public static final String MEETS_MINIMUM = "Meets minimum";
    public static final String BELOW_MINIMUM = "Below minimum";
    public static final String CANT_TELL = "Can't tell";
    public static final String NO_REQUIREMENT = "No specific requirement";
    public static final String RUNS_IN_BROWSER = "Runs in browser";
    public static final String NOT_AVAILABLE = "Not available on this OS";

    /** Best first; used to order the summary counts. */
    public static final List<String> VERDICT_ORDER = List.of(MEETS_RECOMMENDED, MEETS_MINIMUM, NO_REQUIREMENT,
            RUNS_IN_BROWSER, CANT_TELL, BELOW_MINIMUM, NOT_AVAILABLE);

    /** A CPU rule naming a family or generation rather than a model ("Core i5", "8th gen"): can't be scored. */
    private static final Pattern FAMILY =
            Pattern.compile("(\\d+(st|nd|rd|th) gen|core i[3-9]|\\bi[3579]\\b|ryzen|latest-gen)", Pattern.CASE_INSENSITIVE);

    private PartChecks() {
    }

    public static AppPartCheck check(ComponentSummary part, PartRequirement r) {
        return "cpu".equals(part.componentType()) ? checkCpu(part, r) : checkGpu(part, r);
    }

    // ------------------------------------------------------------------ CPU

    static AppPartCheck checkCpu(ComponentSummary cpu, PartRequirement r) {
        String availability = availabilityVerdict(r);
        if (availability != null) {
            return result(r, availability, r.minCpuText(), r.recCpuText(), r.minCpuScore(), r.recCpuScore(),
                    r.minCpuCores(), null, null, List.of(), List.of(), List.of());
        }
        List<String> reasons = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        List<String> notChecked = new ArrayList<>();
        boolean appleSilicon = "Apple silicon".equals(cpu.segment());
        boolean armWindows = "Arm (Windows)".equals(cpu.segment());
        boolean hasMinimum = false;

        if (isTrue(r.requiresAppleSilicon())) {
            hasMinimum = true;
            if (!appleSilicon) {
                reasons.add("needs an Apple silicon chip");
            }
        }
        if (r.minCpuCores() != null) {
            hasMinimum = true;
            if (cpu.cores() != null && cpu.cores() < r.minCpuCores()) {
                reasons.add("needs " + r.minCpuCores() + " cores, this CPU has " + cpu.cores());
            }
        }
        if (r.minCpuScore() != null) {
            hasMinimum = true;
            if (cpu.score() < r.minCpuScore()) {
                reasons.add("CPU Mark " + cpu.score() + " is below the minimum of " + r.minCpuScore()
                        + describe(r.minCpuText()));
            }
        } else if (r.minCpuText() != null && FAMILY.matcher(r.minCpuText()).find()
                && !isTrue(r.requiresAvx2()) && !isTrue(r.requiresAppleSilicon())) {
            String text = r.minCpuText().toLowerCase();
            boolean coveredByArchitecture = (appleSilicon && text.contains("apple silicon"))
                    || (armWindows && (text.contains("arm") || text.contains("snapdragon")));
            if (!coveredByArchitecture) {
                unknown.add("the minimum names a CPU family ('" + r.minCpuText() + "'), not a model, so it can't be scored");
            }
        }
        if (isTrue(r.requiresAvx2())) notChecked.add("AVX2 support");
        if (isTrue(r.requiresSse42())) notChecked.add("SSE4.2 support");
        if (isTrue(r.requiresVirtualisation())) notChecked.add("hardware virtualisation");
        if (r.minCpuGhz() != null) notChecked.add("clock speed (needs " + plain(r.minCpuGhz()) + " GHz)");

        boolean hasRecommended = r.recCpuScore() != null || isTrue(r.recRequiresAppleSilicon());
        boolean meetsRecommended = (r.recCpuScore() == null || cpu.score() >= r.recCpuScore())
                && (!isTrue(r.recRequiresAppleSilicon()) || appleSilicon);

        String verdict = verdict(reasons, unknown, hasMinimum, hasRecommended, meetsRecommended, false);
        List<String> why = reasons.isEmpty() ? unknown : reasons;
        return result(r, verdict, r.minCpuText(), r.recCpuText(), r.minCpuScore(), r.recCpuScore(), r.minCpuCores(),
                null, null, why, List.of(), notChecked);
    }

    // ------------------------------------------------------------------ GPU

    static AppPartCheck checkGpu(ComponentSummary gpu, PartRequirement r) {
        String availability = availabilityVerdict(r);
        if (availability != null) {
            return result(r, availability, r.minGpuText(), r.recGpuText(), r.minGpuScore(), r.recGpuScore(), null,
                    r.minVramGb(), r.recVramGb(), List.of(), List.of(), List.of());
        }
        List<String> reasons = new ArrayList<>();
        List<String> caveats = new ArrayList<>();
        List<String> notChecked = new ArrayList<>();
        boolean integrated = gpu.vramGb() == null;
        boolean hasMinimum = false;

        if (r.minVramGb() != null) {
            hasMinimum = true;
            if (integrated) {
                if (!isTrue(r.minVramSharedOk())) {
                    reasons.add("needs " + plain(r.minVramGb()) + " GB of dedicated video memory; integrated graphics share system memory");
                }
            } else if (gpu.vramGb().compareTo(r.minVramGb()) < 0) {
                reasons.add("has " + plain(gpu.vramGb()) + " GB of video memory, needs " + plain(r.minVramGb()) + " GB");
            }
        }
        if (r.minGpuScore() != null) {
            hasMinimum = true;
            if (gpu.score() < r.minGpuScore()) {
                reasons.add("G3D Mark " + gpu.score() + " is below the minimum of " + r.minGpuScore()
                        + describe(r.minGpuText()));
            }
        }
        if (r.minDirectx() != null) notChecked.add("DirectX " + plain(r.minDirectx()));
        if (r.minOpengl() != null && !"macOS".equals(r.os())) notChecked.add("OpenGL " + plain(r.minOpengl()));
        if (isTrue(r.requiresVulkan13())) notChecked.add("Vulkan 1.3");
        if (isTrue(r.requiresMetal())) notChecked.add("Metal");
        boolean certifiedOnly = isTrue(r.requiresCertifiedGpu());
        if (certifiedOnly) caveats.add("the vendor only supports certified workstation GPUs");

        boolean hasRecommended = r.recGpuScore() != null || r.recVramGb() != null;
        boolean meetsRecommended = (r.recGpuScore() == null || gpu.score() >= r.recGpuScore())
                && (r.recVramGb() == null || (integrated ? isTrue(r.recVramSharedOk())
                                                         : gpu.vramGb().compareTo(r.recVramGb()) >= 0));

        String verdict = verdict(reasons, List.of(), hasMinimum, hasRecommended, meetsRecommended, certifiedOnly);
        return result(r, verdict, r.minGpuText(), r.recGpuText(), r.minGpuScore(), r.recGpuScore(), null,
                r.minVramGb(), r.recVramGb(), reasons, caveats, notChecked);
    }

    // ------------------------------------------------------------------ shared

    private static String availabilityVerdict(PartRequirement r) {
        if ("Not available".equals(r.availability())) return NOT_AVAILABLE;
        if ("Browser".equals(r.availability())) return RUNS_IN_BROWSER;
        return null;
    }

    private static String verdict(List<String> reasons, List<String> unknown, boolean hasMinimum,
                                  boolean hasRecommended, boolean meetsRecommended, boolean blockRecommended) {
        if (!reasons.isEmpty()) return BELOW_MINIMUM;
        if (!unknown.isEmpty()) return CANT_TELL;
        boolean recommended = hasRecommended && meetsRecommended && !blockRecommended;
        if (!hasMinimum) return recommended ? MEETS_RECOMMENDED : NO_REQUIREMENT;
        return recommended ? MEETS_RECOMMENDED : MEETS_MINIMUM;
    }

    private static AppPartCheck result(PartRequirement r, String verdict, String minimum, String recommended,
                                       Integer minScore, Integer recScore, Integer minCores,
                                       BigDecimal minVram, BigDecimal recVram,
                                       List<String> reasons, List<String> caveats, List<String> notChecked) {
        return new AppPartCheck(r.appName(), r.category(), r.os(), verdict, minimum, recommended, minScore, recScore,
                minCores, minVram, recVram, List.copyOf(reasons), List.copyOf(caveats), List.copyOf(notChecked));
    }

    private static boolean isTrue(Boolean b) {
        return Boolean.TRUE.equals(b);
    }

    private static String describe(String vendorText) {
        return vendorText == null ? "" : " (" + vendorText + ")";
    }

    /** 4.00 -> "4", 1.60 -> "1.6" */
    static String plain(BigDecimal n) {
        return n.stripTrailingZeros().toPlainString();
    }
}
