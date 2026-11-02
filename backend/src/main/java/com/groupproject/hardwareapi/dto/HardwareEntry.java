package com.groupproject.hardwareapi.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * A computer an admin wants added to the catalogue: the body of POST and PUT /api/admin/hardware.
 *
 * <p>A draft may be incomplete (only {@code model} is required to save one). Whether it's complete and consistent
 * enough to approve is decided by HardwareEntryValidator, which lists every problem as an "issue". The annotations
 * here only stop absurdly long values being stored.
 *
 * <p>Example (abridged):
 * <pre>
 * {"brand": "Dell", "model": "Latitude 7490 (i5-8350U, 16 GB, 256 GB)", "year": 2018, "formFactor": "laptop",
 *  "os": "Windows", "windowsEdition": "Pro", "osVersionMax": 11, "cpuComponentId": "cpu-core-i5-8350u",
 *  "boostGhz": 3.6, "gpuComponentId": null, "ramGb": 16, "storageGb": 256, "storageType": "NVMe SSD",
 *  "source": "(link to the spec sheet)",
 *  "upgrades": {"ram": "2", "ramMaxGb": 32, "storage": "M2", "gpu": "N", "cpu": "N"},
 *  "features": {"displayIn": 14.0, "batteryWh": 60, "ports": {"usbC": 1, "thunderbolt": 1, "usbA": 3, ...},
 *               "wifi": "Wi-Fi 5", "bluetooth": 4.2, "confidence": "high", "sources": ["https://..."]}}
 * </pre>
 *
 * @param osVersionMax   the newest OS version it can run: 10 or 11 for Windows, e.g. 15.7 for macOS
 * @param cpuComponentId a CPU from GET /api/components?type=cpu
 * @param gpuComponentId a separate graphics card or chip from GET /api/components?type=gpu; null = the CPU's own
 *                       graphics (Apple silicon always has its own)
 * @param vramGb         the GPU's own memory; only with gpuComponentId
 * @param source         a link to the manufacturer's spec sheet or a retail listing for this exact configuration
 */
public record HardwareEntry(
        @Size(max = 40, message = "must be at most 40 characters") String brand,
        @NotBlank(message = "model is required") @Size(max = 150, message = "must be at most 150 characters") String model,
        Integer year,
        @Size(max = 20, message = "must be at most 20 characters") String formFactor,
        @Size(max = 20, message = "must be at most 20 characters") String os,
        @Size(max = 30, message = "must be at most 30 characters") String windowsEdition,
        BigDecimal osVersionMax,
        @Size(max = 80, message = "must be at most 80 characters") String cpuComponentId,
        BigDecimal boostGhz,
        @Size(max = 80, message = "must be at most 80 characters") String gpuComponentId,
        BigDecimal vramGb,
        BigDecimal ramGb,
        BigDecimal storageGb,
        @Size(max = 20, message = "must be at most 20 characters") String storageType,
        @Size(max = 500, message = "must be at most 500 characters") String source,
        @Size(max = 1000, message = "must be at most 1000 characters") String notes,
        @Valid Upgrades upgrades,
        @Valid Features features) {

    public HardwareEntry {
        brand = trim(brand);
        model = trim(model);
        formFactor = trim(formFactor);
        os = trim(os);
        windowsEdition = trim(windowsEdition);
        cpuComponentId = trim(cpuComponentId);
        gpuComponentId = trim(gpuComponentId);
        storageType = trim(storageType);
        source = trim(source);
        notes = trim(notes);
    }

    static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /**
     * What can be upgraded, in the pipeline's codes (GET /api/admin/hardware/options lists them).
     *
     * @param ram      S soldered, 2 two SO-DIMM slots, M soldered + one slot, 1 one slot, 2D/4D desktop DIMM slots,
     *                 T slots inside the case (technician), U unknown
     * @param ramMaxGb the most RAM it supports (leave out if unknown, or if the RAM is soldered)
     * @param storage  M2, M2+ (plus a second slot or bay), X soldered/proprietary, E soldered eMMC, T technician, U
     * @param gpu      N none (laptops, all-in-ones, mini PCs), F full-height PCIe, L low-profile only, R riser kit
     * @param cpu      N soldered, or the socket and the range it takes, e.g. "LGA1700 (Intel 12th–14th gen)"
     */
    public record Upgrades(
            @Size(max = 4, message = "must be at most 4 characters") String ram,
            BigDecimal ramMaxGb,
            @Size(max = 4, message = "must be at most 4 characters") String storage,
            @Size(max = 4, message = "must be at most 4 characters") String gpu,
            @Size(max = 80, message = "must be at most 80 characters") String cpu) {

        public Upgrades {
            ram = trim(ram);
            storage = trim(storage);
            gpu = trim(gpu);
            cpu = trim(cpu);
        }
    }

    /**
     * Screen, battery, ports and wireless, as in the catalogue's computer_feature table.
     *
     * @param confidence high (the maker's spec for this exact model), medium (a reliable review, or variants exist) or
     *                   low
     * @param sources    links the figures came from (at least one)
     */
    public record Features(
            BigDecimal displayIn,
            BigDecimal batteryWh,
            BigDecimal batteryClaimedHours,
            @Valid Ports ports,
            @Size(max = 10, message = "must be at most 10 characters") String wifi,
            BigDecimal bluetooth,
            @Size(max = 10, message = "must be at most 10 characters") String confidence,
            @Size(max = 10, message = "at most 10 sources")
            List<@Size(max = 500, message = "each source must be at most 500 characters") String> sources,
            @Size(max = 1000, message = "must be at most 1000 characters") String notes) {

        public Features {
            wifi = trim(wifi);
            confidence = trim(confidence);
            notes = trim(notes);
            sources = sources == null ? null
                    : sources.stream().map(HardwareEntry::trim).filter(Objects::nonNull).toList();
        }
    }

    /** How many of each port; thunderbolt counts USB-C ports that are Thunderbolt or USB4 (so it's at most usbC). */
    public record Ports(Integer usbC, Integer thunderbolt, Integer usbA, Integer hdmi, Integer displayPort,
                        Integer ethernet, Integer sdCard, Integer headphone) {
    }
}
