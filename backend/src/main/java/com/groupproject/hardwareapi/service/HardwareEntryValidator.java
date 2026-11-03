package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.EntryIssue;
import com.groupproject.hardwareapi.dto.HardwareEntry;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Decides whether a hardware entry is complete and consistent enough to go into the catalogue, and lists every
 * problem it finds. An entry can only be approved with no issues, and the pipeline repeats these checks before
 * importing (pipeline_source/computers/import_submissions.py), so the two must be kept in step.
 *
 * <p>Checked: every required field is there and in range; codes come from the allowed lists; the CPU and GPU exist
 * in the parts database; the parts and OS fit together (Apple silicon only in Macs, Snapdragon only with Windows, a
 * CPU without graphics needs a GPU); laptops have a screen and battery and desktops no battery; upgrade codes suit
 * the form factor; links are http(s); and the model isn't already in the catalogue.
 */
@Component
public class HardwareEntryValidator {

    public static final Set<String> FORM_FACTORS = Set.of("laptop", "desktop");
    public static final Set<String> OSES = Set.of("Windows", "macOS");
    public static final Set<String> WINDOWS_EDITIONS = Set.of("Home", "Home (S mode)", "Pro", "Education", "Enterprise");
    public static final Set<String> STORAGE_TYPES = Set.of("SSD", "NVMe SSD", "eMMC", "UFS", "HDD", "Fusion Drive");
    public static final Map<String, String> RAM_UPGRADES = Map.of(
            "S", "Soldered (not upgradeable)", "2", "Two SO-DIMM slots", "M", "Soldered + one SO-DIMM slot",
            "1", "One SO-DIMM slot", "2D", "Two desktop DIMM slots", "4D", "Four desktop DIMM slots",
            "T", "Slots inside the case (technician job)", "U", "Unknown");
    public static final Map<String, String> STORAGE_UPGRADES = Map.of(
            "M2", "Replaceable M.2 SSD", "M2+", "Replaceable M.2 SSD + extra slot/bay",
            "X", "Soldered / proprietary (not upgradeable)", "E", "Soldered eMMC (not upgradeable)",
            "T", "Replaceable by a technician only", "U", "Unknown");
    public static final Map<String, String> GPU_UPGRADES = Map.of(
            "N", "Built in (not upgradeable)", "F", "Full-height PCIe x16 slot", "L", "Low-profile PCIe cards only",
            "R", "Only with an optional riser kit");
    public static final Set<String> WIFI = Set.of("Wi-Fi 4", "Wi-Fi 5", "Wi-Fi 6", "Wi-Fi 6E", "Wi-Fi 7");
    public static final Set<String> CONFIDENCE = Set.of("high", "medium", "low");
    public static final int FIRST_YEAR = 2010;

    private final ComponentDao components;
    private final CatalogueDao catalogue;

    public HardwareEntryValidator(ComponentDao components, CatalogueDao catalogue) {
        this.components = components;
        this.catalogue = catalogue;
    }

    /** Everything wrong with the entry; empty means it can be approved. */
    public List<EntryIssue> check(HardwareEntry e) {
        Issues issues = new Issues();
        boolean laptop = "laptop".equals(e.formFactor());
        boolean desktop = "desktop".equals(e.formFactor());

        // ---- identity
        issues.text("brand", e.brand(), 1, 40);
        issues.text("model", e.model(), 5, 150);
        if (e.model() != null && catalogue.findComputerIdByModel(e.model()).isPresent()) {
            issues.add("model", "is already in the catalogue");
        }
        int lastYear = Clocks.now().getYear() + 1;
        if (e.year() == null) {
            issues.add("year", "is required");
        } else if (e.year() < FIRST_YEAR || e.year() > lastYear) {
            issues.add("year", "must be " + FIRST_YEAR + " to " + lastYear);
        }
        issues.oneOf("formFactor", e.formFactor(), FORM_FACTORS);

        // ---- operating system
        issues.oneOf("os", e.os(), OSES);
        if ("Windows".equals(e.os())) {
            issues.oneOf("windowsEdition", e.windowsEdition(), WINDOWS_EDITIONS);
            if (e.osVersionMax() == null) {
                issues.add("osVersionMax", "is required");
            } else if (!isOneOf(e.osVersionMax(), "10", "11")) {
                issues.add("osVersionMax", "must be 10 or 11 for Windows");
            }
        } else if ("macOS".equals(e.os())) {
            if (e.windowsEdition() != null) {
                issues.add("windowsEdition", "must be left out for a Mac");
            }
            issues.range("osVersionMax", e.osVersionMax(), "10.13", "30", true);
            if (e.brand() != null && !e.brand().equals("Apple")) {
                issues.add("brand", "must be Apple for a Mac");
            }
        }
        if ("Apple".equals(e.brand()) && e.os() != null && !"macOS".equals(e.os())) {
            issues.add("os", "must be macOS for an Apple computer");
        }

        // ---- processor and graphics
        Optional<ComponentSummary> cpu = Optional.empty();
        if (e.cpuComponentId() == null) {
            issues.add("cpuComponentId", "is required (search GET /api/components?type=cpu)");
        } else {
            cpu = components.findComponent(e.cpuComponentId()).filter(c -> "cpu".equals(c.componentType()));
            if (cpu.isEmpty()) {
                issues.add("cpuComponentId", "isn't a CPU in the parts database");
            }
        }
        boolean appleSilicon = cpu.map(c -> c.name().startsWith("Apple")).orElse(false);
        boolean snapdragon = cpu.map(c -> c.name().contains("Snapdragon")).orElse(false);
        if (appleSilicon && e.os() != null && !"macOS".equals(e.os())) {
            issues.add("cpuComponentId", "is Apple silicon, which only runs macOS");
        }
        if (snapdragon && "macOS".equals(e.os())) {
            issues.add("cpuComponentId", "is a Snapdragon chip, which runs Windows, not macOS");
        }
        issues.range("boostGhz", e.boostGhz(), "0.5", "7", true);

        if (e.gpuComponentId() != null) {
            Optional<ComponentSummary> gpu = components.findComponent(e.gpuComponentId())
                    .filter(g -> "gpu".equals(g.componentType()));
            if (gpu.isEmpty()) {
                issues.add("gpuComponentId", "isn't a GPU in the parts database");
            } else if ("Integrated".equals(gpu.get().segment())) {
                issues.add("gpuComponentId", "is built-in graphics: leave gpuComponentId out to use the CPU's own");
            }
            if (appleSilicon) {
                issues.add("gpuComponentId", "must be left out: Apple silicon has its own graphics");
            }
            issues.range("vramGb", e.vramGb(), "0.5", "64", true);
        } else {
            if (e.vramGb() != null) {
                issues.add("vramGb", "only goes with a separate GPU (gpuComponentId)");
            }
            if (cpu.isPresent() && !appleSilicon && cpu.get().integratedGpu() == null) {
                issues.add("gpuComponentId", "is required: this CPU has no built-in graphics");
            }
        }

        // ---- memory, storage, source
        issues.range("ramGb", e.ramGb(), "1", "512", true);
        issues.range("storageGb", e.storageGb(), "16", "100000", true);
        issues.oneOf("storageType", e.storageType(), STORAGE_TYPES);
        issues.link("source", e.source());

        // ---- upgrades (Apple silicon Macs are filled in by the pipeline: nothing on them is upgradeable)
        HardwareEntry.Upgrades u = e.upgrades();
        if (u == null) {
            if (!appleSilicon) {
                issues.add("upgrades", "are required (what can be upgraded)");
            }
        } else {
            issues.oneOf("upgrades.ram", u.ram(), RAM_UPGRADES.keySet());
            if ("S".equals(u.ram())) {
                if (u.ramMaxGb() != null && e.ramGb() != null && u.ramMaxGb().compareTo(e.ramGb()) != 0) {
                    issues.add("upgrades.ramMaxGb", "must equal ramGb (or be left out) when the RAM is soldered");
                }
            } else if (u.ramMaxGb() != null) {
                issues.range("upgrades.ramMaxGb", u.ramMaxGb(), "1", "1024", true);
                if (e.ramGb() != null && u.ramMaxGb().compareTo(e.ramGb()) < 0) {
                    issues.add("upgrades.ramMaxGb", "can't be less than ramGb");
                }
            }
            if (laptop && ("2D".equals(u.ram()) || "4D".equals(u.ram()))) {
                issues.add("upgrades.ram", "desktop DIMM slots (2D, 4D) don't fit a laptop");
            }
            issues.oneOf("upgrades.storage", u.storage(), STORAGE_UPGRADES.keySet());
            issues.oneOf("upgrades.gpu", u.gpu(), GPU_UPGRADES.keySet());
            if (laptop && u.gpu() != null && !"N".equals(u.gpu())) {
                issues.add("upgrades.gpu", "must be N for a laptop");
            }
            if (u.cpu() == null) {
                issues.add("upgrades.cpu", "is required: N, or the socket and the CPUs it takes");
            } else if (!"N".equals(u.cpu())) {
                if (laptop) {
                    issues.add("upgrades.cpu", "must be N for a laptop");
                } else if (u.cpu().length() < 3) {
                    issues.add("upgrades.cpu", "give the socket and the CPUs it takes, e.g. \"AM4 (Ryzen 1000–5000)\"");
                }
            }
        }

        // ---- screen, battery, ports, wireless
        HardwareEntry.Features f = e.features();
        if (f == null) {
            issues.add("features", "are required (screen, battery, ports and wireless)");
        } else {
            if (laptop) {
                issues.range("features.displayIn", f.displayIn(), "10", "19", true);
                issues.range("features.batteryWh", f.batteryWh(), "20", "110", true);
                if (f.wifi() == null) {
                    issues.add("features.wifi", "is required for a laptop");
                }
            } else if (desktop) {
                issues.range("features.displayIn", f.displayIn(), "15", "35", false);   // all-in-ones only
                if (f.batteryWh() != null) {
                    issues.add("features.batteryWh", "must be left out for a desktop");
                }
            }
            if (f.batteryClaimedHours() != null) {
                if (f.batteryWh() == null) {
                    issues.add("features.batteryClaimedHours", "only goes with a battery");
                }
                issues.range("features.batteryClaimedHours", f.batteryClaimedHours(), "1", "40", false);
            }
            ports(issues, f.ports());
            if (f.wifi() != null) {
                issues.oneOf("features.wifi", f.wifi(), WIFI);
            }
            issues.range("features.bluetooth", f.bluetooth(), "4", "6", false);
            issues.oneOf("features.confidence", f.confidence(), CONFIDENCE);
            if (f.sources() == null || f.sources().isEmpty()) {
                issues.add("features.sources", "give at least one link the figures came from");
            } else {
                for (String s : f.sources()) {
                    issues.link("features.sources", s);
                }
            }
        }
        return issues.list;
    }

    private static void ports(Issues issues, HardwareEntry.Ports p) {
        if (p == null) {
            issues.add("features.ports", "are required (use 0 for none)");
            return;
        }
        Object[][] counts = {{"usbC", p.usbC()}, {"thunderbolt", p.thunderbolt()}, {"usbA", p.usbA()},
                {"hdmi", p.hdmi()}, {"displayPort", p.displayPort()}, {"ethernet", p.ethernet()},
                {"sdCard", p.sdCard()}, {"headphone", p.headphone()}};
        for (Object[] c : counts) {
            Integer n = (Integer) c[1];
            String field = "features.ports." + c[0];
            if (n == null) {
                issues.add(field, "is required (use 0 for none)");
            } else if (n < 0 || n > 20) {
                issues.add(field, "must be 0 to 20");
            }
        }
        if (p.usbC() != null && p.thunderbolt() != null && p.thunderbolt() > p.usbC()) {
            issues.add("features.ports.thunderbolt", "can't be more than usbC (Thunderbolt ports are USB-C ports)");
        }
    }

    private static boolean isOneOf(BigDecimal value, String... allowed) {
        for (String a : allowed) {
            if (value.compareTo(new BigDecimal(a)) == 0) {
                return true;
            }
        }
        return false;
    }

    /** Collects issues, with the common checks. */
    private static final class Issues {
        final List<EntryIssue> list = new ArrayList<>();

        void add(String field, String message) {
            list.add(new EntryIssue(field, message));
        }

        void text(String field, String value, int min, int max) {
            if (value == null) {
                add(field, "is required");
            } else if (value.length() < min || value.length() > max) {
                add(field, "must be " + min + " to " + max + " characters");
            }
        }

        void oneOf(String field, String value, Set<String> allowed) {
            if (value == null) {
                add(field, "is required");
            } else if (!allowed.contains(value)) {
                add(field, "must be one of " + allowed.stream().sorted().toList());
            }
        }

        void range(String field, BigDecimal value, String min, String max, boolean required) {
            if (value == null) {
                if (required) {
                    add(field, "is required");
                }
            } else if (value.compareTo(new BigDecimal(min)) < 0 || value.compareTo(new BigDecimal(max)) > 0) {
                add(field, "must be " + min + " to " + max);
            }
        }

        void link(String field, String value) {
            if (value == null) {
                add(field, "is required (a link to where the figures came from)");
                return;
            }
            try {
                URI uri = new URI(value);
                if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null) {
                    add(field, "must be an http(s) link");
                }
            } catch (Exception ex) {
                add(field, "must be an http(s) link");
            }
        }
    }
}
