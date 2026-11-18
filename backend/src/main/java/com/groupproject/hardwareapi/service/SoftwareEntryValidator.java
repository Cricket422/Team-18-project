package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.EntryIssue;
import com.groupproject.hardwareapi.dto.SoftwareEntry;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Platform;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Requirements;
import com.groupproject.hardwareapi.model.CatalogueApp;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Decides whether a software entry is complete and consistent enough to go into the catalogue, and lists every
 * problem it finds. An entry can only be approved with no issues, and the pipeline repeats these checks before
 * importing (pipeline_source/software/import_software.py), so the two must be kept in step.
 *
 * <p>Checked: the name, category and type; a new app isn't already in the catalogue, and an edit points at an app
 * that is and keeps its name; there's one row each for Windows, macOS and Linux and the app is available on at least
 * one; apps that don't run natively on an OS have no requirements there; numbers are in range and recommended is at
 * least minimum (parts compared by benchmark score); CPUs and GPUs exist in the parts database; DirectX is only for Windows and "Apple silicon only" only
 * for macOS; links are http(s); and an edit actually changes something the catalogue shows.
 */
@Component
public class SoftwareEntryValidator {

    public static final Set<String> KINDS = Set.of("new", "edit");
    public static final List<String> OSES = List.of("Windows", "macOS", "Linux");
    public static final Set<String> AVAILABILITIES = Set.of("Native", "Command line only", "Browser", "Not available");
    public static final Set<String> CATEGORIES = Set.of(
            "3D / CAD", "3D / game dev", "AI assistant", "Audio", "Browser", "Business", "Cloud storage",
            "Communication", "Creative", "Data / analytics", "Development", "Gaming", "Hardware tool", "Local AI",
            "Media", "Office", "Productivity", "Security", "Utility");
    public static final Set<String> APP_TYPES = Set.of(
            "Desktop app", "Game", "Desktop + web", "Web + desktop", "Web app", "Runtime",
            "Desktop + browser extension", "Editor extension", "OS feature", "Server app");
    public static final int MAX_PARTS = 3;

    private final ComponentDao components;
    private final CatalogueDao catalogue;

    public SoftwareEntryValidator(ComponentDao components, CatalogueDao catalogue) {
        this.components = components;
        this.catalogue = catalogue;
    }

    /** Everything wrong with the entry; empty means it can be approved. */
    public List<EntryIssue> check(SoftwareEntry e) {
        EntryIssues issues = new EntryIssues();
        boolean edit = "edit".equals(e.kind());

        // ---- which app
        issues.oneOf("kind", e.kind(), KINDS);
        issues.text("appName", e.appName(), 2, 80);
        Optional<CatalogueApp> current = Optional.empty();
        if (edit) {
            if (e.appId() == null) {
                issues.add("appId", "is required for an edit (the app's ID from GET /api/applications)");
            } else {
                current = catalogue.findApp(e.appId());
                if (current.isEmpty()) {
                    issues.add("appId", "isn't an app in the catalogue");
                } else if (!current.get().active()) {
                    issues.add("appId", "has been retired from the catalogue, so it can't be edited here");
                } else if (e.appName() != null && !e.appName().equals(current.get().appName())) {
                    issues.add("appName", "can't be changed in an edit (the pipeline gives each app its ID by name):"
                            + " it must stay '" + current.get().appName() + "'");
                }
            }
        } else if ("new".equals(e.kind())) {
            if (e.appId() != null) {
                issues.add("appId", "must be left out for a new app (the pipeline gives it an ID)");
            }
            if (e.appName() != null) {
                catalogue.findAppIdByName(e.appName()).ifPresent(id -> issues.add("appName",
                        "is already in the catalogue (app " + id + "): edit that app instead"));
            }
        }

        // ---- about the app
        issues.oneOf("category", e.category(), CATEGORIES);
        if (e.appType() != null || !edit) {
            issues.oneOf("appType", e.appType(), APP_TYPES);
        }
        issues.link("sourceUrl", e.sourceUrl());

        // ---- one row per OS
        List<Platform> platforms = e.platforms() == null ? List.of() : e.platforms();
        Set<String> seen = new HashSet<>();
        boolean availableSomewhere = false;
        for (int i = 0; i < platforms.size(); i++) {
            Platform p = platforms.get(i);
            String at = "platforms[" + i + "]";
            if (p == null) {
                issues.add(at, "is empty");
                continue;
            }
            if (p.os() != null && OSES.contains(p.os()) && !seen.add(p.os())) {
                issues.add(at + ".os", p.os() + " is listed twice");
            }
            availableSomewhere |= p.availability() != null && !"Not available".equals(p.availability());
            platform(issues, at, p);
        }
        Set<String> missing = new LinkedHashSet<>(OSES);
        missing.removeAll(seen);
        if (!missing.isEmpty()) {
            issues.add("platforms", "needs a row for " + String.join(", ", missing)
                    + " (one each for Windows, macOS and Linux; use availability \"Not available\" where it doesn't run)");
        } else if (!availableSomewhere) {
            issues.add("platforms", "the app must be available on at least one OS");
        }

        // ---- an edit must change something the catalogue shows
        if (current.isPresent() && current.get().active() && issues.list.isEmpty()
                && SoftwareText.sameRows(SoftwareText.rows(e, this::partName), current.get().requirements())
                && e.category().equals(current.get().category())) {
            issues.add("platforms", "this edit doesn't change anything the catalogue shows");
        }
        return issues.list;
    }

    private void platform(EntryIssues issues, String at, Platform p) {
        issues.oneOf(at + ".os", p.os(), new HashSet<>(OSES));
        issues.oneOf(at + ".availability", p.availability(), AVAILABILITIES);
        if (p.sourceUrl() != null) {
            issues.link(at + ".sourceUrl", p.sourceUrl());
        }
        if (p.availability() == null || !AVAILABILITIES.contains(p.availability())) {
            return;
        }
        if (!SoftwareText.runsNatively(p.availability())) {
            String why = "must be left out when availability is " + p.availability();
            if (!isEmpty(p.minimum())) {
                issues.add(at + ".minimum", why);
            }
            if (!isEmpty(p.recommended())) {
                issues.add(at + ".recommended", why);
            }
            if (p.minOsVersion() != null) {
                issues.add(at + ".minOsVersion", why);
            }
            if (Boolean.TRUE.equals(p.appleSiliconOnly())) {
                issues.add(at + ".appleSiliconOnly", why);
            }
            return;
        }

        issues.text(at + ".osVersions", p.osVersions(), 2, 200);
        if ("Windows".equals(p.os())) {
            issues.range(at + ".minOsVersion", p.minOsVersion(), "7", "11", false);
        } else if ("macOS".equals(p.os())) {
            issues.range(at + ".minOsVersion", p.minOsVersion(), "10", "30", false);
        } else if (p.minOsVersion() != null) {
            issues.add(at + ".minOsVersion", "isn't used for Linux (describe the versions in osVersions)");
        }
        if (Boolean.TRUE.equals(p.appleSiliconOnly()) && !"macOS".equals(p.os())) {
            issues.add(at + ".appleSiliconOnly", "is only for macOS");
        }
        requirements(issues, at + ".minimum", p.minimum(), p.os());
        requirements(issues, at + ".recommended", p.recommended(), p.os());

        Requirements min = p.minimum();
        Requirements rec = p.recommended();
        if (min != null && rec != null) {
            atLeast(issues, at + ".recommended.cpuCores", decimal(rec.cpuCores()), decimal(min.cpuCores()));
            atLeast(issues, at + ".recommended.ramGb", rec.ramGb(), min.ramGb());
            atLeast(issues, at + ".recommended.vramGb", rec.vramGb(), min.vramGb());
            atLeast(issues, at + ".recommended.directX", decimal(rec.directX()), decimal(min.directX()));
            atLeast(issues, at + ".recommended.storageGb", rec.storageGb(), min.storageGb());
            fasterParts(issues, at + ".recommended.cpuComponentIds", rec.cpuComponentIds(), min.cpuComponentIds());
            fasterParts(issues, at + ".recommended.gpuComponentIds", rec.gpuComponentIds(), min.gpuComponentIds());
        }
    }

    private void requirements(EntryIssues issues, String at, Requirements r, String os) {
        if (r == null) {
            return;
        }
        boolean cpuPicked = notEmpty(r.cpuComponentIds()) || r.cpuCores() != null || Boolean.TRUE.equals(r.avx2());
        if (r.cpuText() != null && cpuPicked) {
            issues.add(at + ".cpuText", "use either the CPU wording or the CPU fields (parts, cores, AVX2), not both");
        }
        parts(issues, at + ".cpuComponentIds", r.cpuComponentIds(), "cpu", "CPU");
        issues.range(at + ".cpuCores", decimal(r.cpuCores()), "1", "128", false);
        issues.range(at + ".ramGb", r.ramGb(), "0.5", "1024", false);

        boolean gpuPicked = notEmpty(r.gpuComponentIds()) || r.directX() != null
                || Boolean.TRUE.equals(r.certifiedGpu());
        if (r.gpuText() != null && gpuPicked) {
            issues.add(at + ".gpuText", "use either the GPU wording or the GPU fields (parts, DirectX, certified),"
                    + " not both");
        }
        parts(issues, at + ".gpuComponentIds", r.gpuComponentIds(), "gpu", "GPU");
        issues.range(at + ".vramGb", r.vramGb(), "0.25", "128", false);
        if (r.directX() != null && !"Windows".equals(os)) {
            issues.add(at + ".directX", "is only for Windows");
        } else {
            issues.range(at + ".directX", decimal(r.directX()), "9", "12", false);
        }
        issues.range(at + ".storageGb", r.storageGb(), "0.01", "50000", false);
    }

    private void parts(EntryIssues issues, String at, List<String> ids, String type, String label) {
        if (ids == null) {
            return;
        }
        if (ids.size() > MAX_PARTS) {
            issues.add(at, "can list at most " + MAX_PARTS + " alternatives");
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (id == null || !seen.add(id)) {
                issues.add(at + "[" + i + "]", id == null ? "is empty" : "is listed twice");
            } else if (components.findComponent(id).filter(c -> type.equals(c.componentType())).isEmpty()) {
                issues.add(at + "[" + i + "]", "isn't a " + label + " in the parts database (search GET"
                        + " /api/components?type=" + type + ")");
            }
        }
    }

    /**
     * The recommended parts must be at least as fast as the minimum ones, comparing the slowest alternative on each
     * side (the score the site uses).
     */
    private void fasterParts(EntryIssues issues, String field, List<String> recommended, List<String> minimum) {
        OptionalInt rec = slowest(recommended);
        OptionalInt min = slowest(minimum);
        if (rec.isPresent() && min.isPresent() && rec.getAsInt() < min.getAsInt()) {
            issues.add(field, "must be at least as fast as the minimum (benchmark score " + rec.getAsInt() + " < "
                    + min.getAsInt() + ")");
        }
    }

    /** The lowest benchmark score among these parts; empty if none are given or any is unknown. */
    private OptionalInt slowest(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return OptionalInt.empty();
        }
        int lowest = Integer.MAX_VALUE;
        for (String id : ids) {
            Optional<ComponentSummary> part = id == null ? Optional.empty() : components.findComponent(id);
            if (part.isEmpty()) {
                return OptionalInt.empty();
            }
            lowest = Math.min(lowest, part.get().score());
        }
        return OptionalInt.of(lowest);
    }

    /** A part's name for the requirement wording (its ID if it doesn't exist, which is an issue anyway). */
    String partName(String componentId) {
        return components.findComponent(componentId).map(ComponentSummary::name).orElse(componentId);
    }

    /** Every part the entry picks, by component ID, with its name. */
    Map<String, String> partNames(SoftwareEntry e) {
        Map<String, String> names = new HashMap<>();
        for (Platform p : e.platforms() == null ? List.<Platform>of() : e.platforms()) {
            if (p == null) {
                continue;
            }
            for (Requirements r : new Requirements[]{p.minimum(), p.recommended()}) {
                if (r == null) {
                    continue;
                }
                for (List<String> ids : List.of(nonNull(r.cpuComponentIds()), nonNull(r.gpuComponentIds()))) {
                    ids.forEach(id -> names.put(id, partName(id)));
                }
            }
        }
        return names;
    }

    private static List<String> nonNull(List<String> ids) {
        return ids == null ? List.of() : ids;
    }

    private static boolean notEmpty(List<String> ids) {
        return ids != null && !ids.isEmpty();
    }

    /** True if nothing is stated (unticked boxes count as nothing). */
    static boolean isEmpty(Requirements r) {
        return r == null || (r.cpuText() == null && !notEmpty(r.cpuComponentIds()) && r.cpuCores() == null
                && !Boolean.TRUE.equals(r.avx2()) && r.ramGb() == null && r.gpuText() == null
                && !notEmpty(r.gpuComponentIds()) && r.vramGb() == null && r.directX() == null
                && !Boolean.TRUE.equals(r.certifiedGpu()) && r.storageGb() == null && !Boolean.TRUE.equals(r.ssd()));
    }

    private static BigDecimal decimal(Integer n) {
        return n == null ? null : BigDecimal.valueOf(n);
    }

    private static void atLeast(EntryIssues issues, String field, BigDecimal recommended, BigDecimal minimum) {
        if (recommended != null && minimum != null && recommended.compareTo(minimum) < 0) {
            issues.add(field, "must be at least the minimum (" + minimum.stripTrailingZeros().toPlainString() + ")");
        }
    }
}
