package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.SoftwareEntry;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Platform;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Requirements;
import com.groupproject.hardwareapi.model.AppRequirementRow;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a software entry into the requirement rows the pipeline will write (catalogue.app_requirement), and back.
 *
 * <p>The pipeline describes requirements in words ("Intel Core i5-8400 or AMD Ryzen 5 2600, 4 cores, AVX2") and
 * works out scores and flags from those words (add_benchmarks.py). So the wording built here must be exactly what
 * pipeline_source/software/import_software.py builds: keep {@link #cpuText}, {@link #gpuText} and
 * {@link #osVersionsText} in step with cpu_text, gpu_text and os_versions_text there.
 */
public final class SoftwareText {

    public static final String APPLE_SILICON_ONLY = " (Apple silicon only)";

    private static final Pattern CORES = Pattern.compile("(\\d+) cores");
    private static final Pattern DIRECTX = Pattern.compile("DirectX (\\d+)");

    private SoftwareText() {
    }

    /** "A or B, 4 cores, AVX2"; {@code cpuText} as given if set; null if nothing is stated. */
    public static String cpuText(Requirements r, Function<String, String> nameOf) {
        if (r == null) {
            return null;
        }
        if (r.cpuText() != null) {
            return r.cpuText();
        }
        List<String> parts = new ArrayList<>();
        names(r.cpuComponentIds(), nameOf).ifPresent(parts::add);
        if (r.cpuCores() != null) {
            parts.add(r.cpuCores() + " cores");
        }
        if (Boolean.TRUE.equals(r.avx2())) {
            parts.add("AVX2");
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    /** "A or B, DirectX 12, certified GPU"; {@code gpuText} as given if set; null if nothing is stated. */
    public static String gpuText(Requirements r, Function<String, String> nameOf) {
        if (r == null) {
            return null;
        }
        if (r.gpuText() != null) {
            return r.gpuText();
        }
        List<String> parts = new ArrayList<>();
        names(r.gpuComponentIds(), nameOf).ifPresent(parts::add);
        if (r.directX() != null) {
            parts.add("DirectX " + r.directX());
        }
        if (Boolean.TRUE.equals(r.certifiedGpu())) {
            parts.add("certified GPU");
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private static Optional<String> names(List<String> ids, Function<String, String> nameOf) {
        if (ids == null || ids.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(String.join(" or ", ids.stream().map(id -> Objects.requireNonNullElse(nameOf.apply(id), id))
                .toList()));
    }

    /** The OS versions, with " (Apple silicon only)" added when that's ticked (the pipeline looks for it). */
    public static String osVersionsText(Platform p) {
        String text = p.osVersions();
        if (Boolean.TRUE.equals(p.appleSiliconOnly()) && (text == null || !text.contains("Apple silicon only"))) {
            return text == null ? APPLE_SILICON_ONLY.strip() : text + APPLE_SILICON_ONLY;
        }
        return text;
    }

    public static boolean runsNatively(String availability) {
        return "Native".equals(availability) || "Command line only".equals(availability);
    }

    /**
     * The catalogue rows this entry becomes, one per platform, sorted by OS as {@code CatalogueDao.findApp} sorts
     * them. Requirements are left out unless the app runs natively (the pipeline ignores them otherwise).
     *
     * @param nameOf a part's name from its component ID
     */
    public static List<AppRequirementRow> rows(SoftwareEntry e, Function<String, String> nameOf) {
        if (e.platforms() == null) {
            return List.of();
        }
        List<AppRequirementRow> rows = new ArrayList<>();
        for (Platform p : e.platforms()) {
            if (p == null || p.os() == null) {
                continue;
            }
            String link = p.sourceUrl() != null ? p.sourceUrl() : e.sourceUrl();
            if (!runsNatively(p.availability())) {
                rows.add(new AppRequirementRow(p.os(), p.availability(), p.osVersions(), null, null, null, null, null,
                        null, null, null, null, null, p.notes(), link));
                continue;
            }
            Requirements min = p.minimum();
            Requirements rec = p.recommended();
            rows.add(new AppRequirementRow(p.os(), p.availability(), osVersionsText(p),
                    cpuText(min, nameOf), min == null ? null : min.ramGb(), gpuText(min, nameOf),
                    min == null ? null : min.vramGb(), min == null ? null : min.storageGb(),
                    cpuText(rec, nameOf), rec == null ? null : rec.ramGb(), gpuText(rec, nameOf),
                    rec == null ? null : rec.vramGb(), rec == null ? null : rec.storageGb(), p.notes(), link));
        }
        rows.sort(Comparator.comparing(AppRequirementRow::os));
        return rows;
    }

    /** True if the two sets of rows say the same thing (numbers compared by value, so 8 equals 8.00). */
    public static boolean sameRows(List<AppRequirementRow> a, List<AppRequirementRow> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            AppRequirementRow x = a.get(i);
            AppRequirementRow y = b.get(i);
            boolean same = Objects.equals(x.os(), y.os()) && Objects.equals(x.availability(), y.availability())
                    && Objects.equals(x.osVersions(), y.osVersions())
                    && Objects.equals(x.minCpu(), y.minCpu()) && sameNumber(x.minRamGb(), y.minRamGb())
                    && Objects.equals(x.minGpu(), y.minGpu()) && sameNumber(x.minVramGb(), y.minVramGb())
                    && sameNumber(x.minStorageGb(), y.minStorageGb())
                    && Objects.equals(x.recCpu(), y.recCpu()) && sameNumber(x.recRamGb(), y.recRamGb())
                    && Objects.equals(x.recGpu(), y.recGpu()) && sameNumber(x.recVramGb(), y.recVramGb())
                    && sameNumber(x.recStorageGb(), y.recStorageGb())
                    && Objects.equals(x.notes(), y.notes()) && Objects.equals(x.sourceUrl(), y.sourceUrl());
            if (!same) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameNumber(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    // ------------------------------------------------------------------ reading the catalogue's wording back

    /**
     * Fills in the CPU fields from the catalogue's wording: the parts, cores and AVX2 if it's wording this class
     * built (or plain part names), otherwise the wording as {@code cpuText}.
     *
     * @param idOf a CPU's component ID from its exact name, or null if there's no such CPU
     */
    static CpuFields readCpu(String text, Function<String, String> idOf) {
        if (text == null) {
            return new CpuFields(null, null, null, null);
        }
        List<String> ids = null;
        Integer cores = null;
        Boolean avx2 = null;
        String[] parts = text.split(", ");
        for (int i = 0; i < parts.length; i++) {
            Matcher m = CORES.matcher(parts[i]);
            if (m.matches() && cores == null) {
                cores = Integer.valueOf(m.group(1));
            } else if (parts[i].equals("AVX2") && avx2 == null) {
                avx2 = true;
            } else if (i == 0 && partIds(parts[i], idOf) != null) {
                ids = partIds(parts[i], idOf);
            } else {
                return new CpuFields(text, null, null, null);
            }
        }
        return new CpuFields(null, ids, cores, avx2);
    }

    /** Like {@link #readCpu} for the GPU: parts, DirectX and "certified GPU", otherwise {@code gpuText}. */
    static GpuFields readGpu(String text, Function<String, String> idOf) {
        if (text == null) {
            return new GpuFields(null, null, null, null);
        }
        List<String> ids = null;
        Integer directX = null;
        Boolean certified = null;
        String[] parts = text.split(", ");
        for (int i = 0; i < parts.length; i++) {
            Matcher m = DIRECTX.matcher(parts[i]);
            if (m.matches() && directX == null) {
                directX = Integer.valueOf(m.group(1));
            } else if (parts[i].equals("certified GPU") && certified == null) {
                certified = true;
            } else if (i == 0 && partIds(parts[i], idOf) != null) {
                ids = partIds(parts[i], idOf);
            } else {
                return new GpuFields(text, null, null, null);
            }
        }
        return new GpuFields(null, ids, directX, certified);
    }

    /** Component IDs for "A or B or C" if every name is a known part (at most 3), otherwise null. */
    private static List<String> partIds(String text, Function<String, String> idOf) {
        String[] names = text.split(" or ");
        if (names.length > 3) {
            return null;
        }
        List<String> ids = new ArrayList<>();
        for (String name : names) {
            String id = idOf.apply(name);
            if (id == null) {
                return null;
            }
            ids.add(id);
        }
        return ids;
    }

    record CpuFields(String text, List<String> componentIds, Integer cores, Boolean avx2) {
    }

    record GpuFields(String text, List<String> componentIds, Integer directX, Boolean certified) {
    }
}
