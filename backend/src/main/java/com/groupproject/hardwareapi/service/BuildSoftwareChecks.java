package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AmountCheck;
import com.groupproject.hardwareapi.dto.AppPartCheck;
import com.groupproject.hardwareapi.dto.BuildAppCheck;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.PartRequirement;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.groupproject.hardwareapi.service.PartChecks.BELOW_MINIMUM;
import static com.groupproject.hardwareapi.service.PartChecks.CANT_TELL;
import static com.groupproject.hardwareapi.service.PartChecks.MEETS_MINIMUM;
import static com.groupproject.hardwareapi.service.PartChecks.MEETS_RECOMMENDED;
import static com.groupproject.hardwareapi.service.PartChecks.NOT_AVAILABLE;
import static com.groupproject.hardwareapi.service.PartChecks.NO_REQUIREMENT;
import static com.groupproject.hardwareapi.service.PartChecks.RUNS_IN_BROWSER;

/**
 * How a whole PC build does with one app: the CPU and graphics through {@link PartChecks} (the same rules as the
 * CPU &amp; GPU checks), plus the build's total RAM and storage against the app's numbers. The app's verdict is the
 * worst of the four.
 */
public final class BuildSoftwareChecks {

    /** Which graphics the build has. */
    public enum GraphicsKind { CARD, BUILT_IN, BUILT_IN_UNSCORED, NONE }

    /**
     * @param benchmark  the benchmarked GPU to check (the card, or the CPU's built-in graphics); null if there's none
     * @param name       what to call it; null for NONE
     */
    public record Graphics(GraphicsKind kind, ComponentSummary benchmark, String name) { }

    private BuildSoftwareChecks() {
    }

    public static BuildAppCheck check(PartRequirement r, ComponentSummary cpu, Graphics graphics, BigDecimal ramGb,
                                      BigDecimal storageGb) {
        AppPartCheck cpuCheck = PartChecks.checkCpu(cpu, r);
        String availability = NOT_AVAILABLE.equals(cpuCheck.verdict()) || RUNS_IN_BROWSER.equals(cpuCheck.verdict())
                ? cpuCheck.verdict() : null;
        AppPartCheck gpuCheck = graphics.benchmark() != null ? PartChecks.checkGpu(graphics.benchmark(), r)
                : unscoredGraphics(r, graphics, availability);
        if (availability != null) {
            return new BuildAppCheck(r.appName(), r.category(), availability, cpuCheck, gpuCheck,
                    new AmountCheck(availability, ramGb, r.minRamGb(), r.recRamGb()),
                    new AmountCheck(availability, storageGb, r.minStorageGb(), r.recStorageGb()),
                    List.of(), List.of(), List.of());
        }
        List<String> reasons = new ArrayList<>();
        cpuCheck.reasons().forEach(x -> reasons.add("CPU: " + x));
        gpuCheck.reasons().forEach(x -> reasons.add("Graphics: " + x));
        AmountCheck ram = amount("RAM", ramGb, r.minRamGb(), r.recRamGb(), "the build has no RAM yet", reasons);
        AmountCheck storage = amount("Storage", storageGb, r.minStorageGb(), r.recStorageGb(),
                "the build has no drive yet", reasons);
        List<String> caveats = new ArrayList<>();
        cpuCheck.caveats().forEach(x -> caveats.add("CPU: " + x));
        gpuCheck.caveats().forEach(x -> caveats.add("Graphics: " + x));
        List<String> notChecked = new ArrayList<>(cpuCheck.notChecked());
        notChecked.addAll(gpuCheck.notChecked());
        String verdict = combine(List.of(cpuCheck.verdict(), gpuCheck.verdict(), ram.verdict(), storage.verdict()));
        return new BuildAppCheck(r.appName(), r.category(), verdict, cpuCheck, gpuCheck, ram, storage,
                List.copyOf(reasons), List.copyOf(caveats), List.copyOf(notChecked));
    }

    /** RAM or storage: the build's total against the app's minimum and recommended amounts. */
    static AmountCheck amount(String label, BigDecimal have, BigDecimal min, BigDecimal rec, String none,
                              List<String> reasons) {
        String verdict;
        if (min == null && rec == null) {
            verdict = NO_REQUIREMENT;
        } else if (have == null) {
            verdict = CANT_TELL;
            reasons.add(label + ": " + none);
        } else if (min != null && have.compareTo(min) < 0) {
            verdict = BELOW_MINIMUM;
            reasons.add(label + ": " + gb(have) + " in the build, needs " + gb(min));
        } else if (rec != null && have.compareTo(rec) >= 0) {
            verdict = MEETS_RECOMMENDED;
        } else {
            verdict = min == null ? NO_REQUIREMENT : MEETS_MINIMUM;   // as PartChecks: no minimum, not recommended
        }
        return new AmountCheck(verdict, have, min, rec);
    }

    /** The worst verdict of the parts; "No specific requirement" counts for nothing. */
    static String combine(List<String> verdicts) {
        for (String v : List.of(NOT_AVAILABLE, RUNS_IN_BROWSER, BELOW_MINIMUM, CANT_TELL, MEETS_MINIMUM,
                MEETS_RECOMMENDED)) {
            if (verdicts.contains(v)) {
                return v;
            }
        }
        return NO_REQUIREMENT;
    }

    /** Graphics without a benchmark: no card and either unscored built-in graphics or none at all. */
    static AppPartCheck unscoredGraphics(PartRequirement r, Graphics graphics, String availability) {
        boolean needsGraphics = r.minGpuScore() != null || r.minVramGb() != null || r.recGpuScore() != null
                || r.recVramGb() != null;
        String verdict;
        List<String> reasons = new ArrayList<>();
        if (availability != null) {
            verdict = availability;
        } else if (graphics.kind() == GraphicsKind.NONE) {
            verdict = BELOW_MINIMUM;
            reasons.add("the build has no graphics card, and the CPU has no built-in graphics");
        } else if (!needsGraphics) {
            verdict = NO_REQUIREMENT;
        } else {
            verdict = CANT_TELL;
            reasons.add("the CPU's built-in graphics (" + graphics.name() + ") have no benchmark score");
        }
        return new AppPartCheck(r.appName(), r.category(), r.os(), verdict, r.minGpuText(), r.recGpuText(),
                r.minGpuScore(), r.recGpuScore(), null, r.minVramGb(), r.recVramGb(), List.copyOf(reasons),
                List.of(), List.of());
    }

    static String gb(BigDecimal n) {
        return PartChecks.plain(n) + " GB";
    }
}
