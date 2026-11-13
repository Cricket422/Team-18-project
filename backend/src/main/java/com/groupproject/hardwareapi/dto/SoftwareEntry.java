package com.groupproject.hardwareapi.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Software an admin wants added to the catalogue, or a change to an app already in it: the body of POST and PUT
 * /api/admin/software.
 *
 * <p>A draft may be incomplete (only {@code kind} and {@code appName} are needed to save one). Whether it's complete
 * and consistent enough to approve is decided by SoftwareEntryValidator, which lists every problem as an "issue". The
 * annotations here only stop absurd values being stored.
 *
 * <p>Example (abridged):
 * <pre>
 * {"kind": "new", "appName": "Krita", "category": "Creative", "appType": "Desktop app",
 *  "sourceUrl": "(link to the vendor's requirements page)",
 *  "platforms": [
 *    {"os": "Windows", "availability": "Native", "osVersions": "Windows 10 or later", "minOsVersion": 10,
 *     "minimum": {"cpuComponentIds": ["cpu-core-i3-6100"], "ramGb": 4, "storageGb": 1},
 *     "recommended": {"ramGb": 8, "gpuComponentIds": ["gpu-geforce-gtx-1050"], "directX": 11}},
 *    {"os": "macOS", "availability": "Native", "osVersions": "macOS 12 or later", "minOsVersion": 12, ...},
 *    {"os": "Linux", "availability": "Native", "osVersions": "Ubuntu 22.04 or similar", ...}]}
 * </pre>
 *
 * @param kind      new = add an app; edit = replace the requirements of the app with {@code appId}
 * @param appId     edits only: the app from GET /api/applications (GET /api/admin/software/current/{appId} gives
 *                  its current details to start from)
 * @param appName   for an edit, must stay the app's current name (the pipeline gives each app its ID by name)
 * @param appType   e.g. "Desktop app" or "Game"; for an edit, null keeps the current one
 * @param notes     about the app as a whole; for an edit, null keeps the current notes
 * @param sourceUrl where the requirements came from (used for any OS without its own link)
 * @param platforms exactly one each for Windows, macOS and Linux
 */
public record SoftwareEntry(
        @NotBlank(message = "kind is required")
        @Pattern(regexp = "new|edit", message = "kind must be new or edit") String kind,
        Integer appId,
        @NotBlank(message = "appName is required") @Size(max = 80, message = "must be at most 80 characters") String appName,
        @Size(max = 40, message = "must be at most 40 characters") String category,
        @Size(max = 40, message = "must be at most 40 characters") String appType,
        @Size(max = 500, message = "must be at most 500 characters") String notes,
        @Size(max = 500, message = "must be at most 500 characters") String sourceUrl,
        @Valid @Size(max = 3, message = "must have at most 3 rows (Windows, macOS and Linux)") List<Platform> platforms) {

    /**
     * What the app needs on one OS.
     *
     * @param availability     Native, Command line only, Browser (use the web version) or Not available
     * @param osVersions       the OS versions it runs on, in words, e.g. "Windows 10 or later (64-bit)"
     * @param minOsVersion     the oldest version as a number: 10 or 11 for Windows, e.g. 13 for macOS (not Linux).
     *                         For an edit, null keeps the current value (the website can't see it)
     * @param appleSiliconOnly macOS only: true if Intel Macs can't run it
     * @param notes            shown with this OS's requirements
     * @param sourceUrl        null = the app's sourceUrl
     */
    public record Platform(
            @Size(max = 10, message = "must be at most 10 characters") String os,
            @Size(max = 30, message = "must be at most 30 characters") String availability,
            @Size(max = 200, message = "must be at most 200 characters") String osVersions,
            BigDecimal minOsVersion,
            Boolean appleSiliconOnly,
            @Valid Requirements minimum,
            @Valid Requirements recommended,
            @Size(max = 500, message = "must be at most 500 characters") String notes,
            @Size(max = 500, message = "must be at most 500 characters") String sourceUrl) {
    }

    /**
     * Minimum or recommended hardware. Give the CPU either as parts from the database ({@code cpuComponentIds},
     * plus cores and AVX2 if the vendor says so), which lets the site compare it with any computer, or as
     * {@code cpuText} in the vendor's words when it doesn't name a model (e.g. "Any 64-bit CPU"). The same goes for
     * the GPU. Leave everything out if the vendor states nothing.
     *
     * @param cpuComponentIds 1 to 3 alternatives from GET /api/components?type=cpu ("Core i5-8400 or Ryzen 5 2600")
     * @param cpuCores        the number of cores the vendor asks for
     * @param avx2            true if the CPU must support AVX2
     * @param gpuComponentIds 1 to 3 alternatives from GET /api/components?type=gpu
     * @param vramGb          graphics memory
     * @param directX         Windows only: the DirectX version (9 to 12)
     * @param certifiedGpu    true if only vendor-certified graphics cards are supported (CAD software)
     * @param ssd             true if an SSD is needed (minimum) or advised (recommended). For an edit, null keeps
     *                        the current value (the website can't see it)
     */
    public record Requirements(
            @Size(max = 200, message = "must be at most 200 characters") String cpuText,
            @Size(max = 3, message = "must have at most 3 CPUs")
            List<@Size(max = 80, message = "must be at most 80 characters") String> cpuComponentIds,
            Integer cpuCores,
            Boolean avx2,
            BigDecimal ramGb,
            @Size(max = 200, message = "must be at most 200 characters") String gpuText,
            @Size(max = 3, message = "must have at most 3 GPUs")
            List<@Size(max = 80, message = "must be at most 80 characters") String> gpuComponentIds,
            BigDecimal vramGb,
            Integer directX,
            Boolean certifiedGpu,
            BigDecimal storageGb,
            Boolean ssd) {
    }
}
