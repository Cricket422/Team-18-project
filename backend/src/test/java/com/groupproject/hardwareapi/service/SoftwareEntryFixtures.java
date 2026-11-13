package com.groupproject.hardwareapi.service;

/** Shared test data for software submissions: a complete new app, using real parts from the sample catalogue. */
public final class SoftwareEntryFixtures {

    private SoftwareEntryFixtures() {
    }

    /** A complete, valid new app called "Paint Studio" (not in the sample catalogue). */
    public static final String VALID_NEW_APP = """
            {"kind": "new", "appName": "Paint Studio", "category": "Creative", "appType": "Desktop app",
             "sourceUrl": "https://example.com/paint-studio/requirements",
             "platforms": [
               {"os": "Windows", "availability": "Native", "osVersions": "Windows 10 or later (64-bit)",
                "minOsVersion": 10,
                "minimum": {"cpuComponentIds": ["cpu-i5-8400", "cpu-ryzen-5-2600"], "cpuCores": 4, "ramGb": 8,
                            "gpuComponentIds": ["gpu-gtx-1060"], "vramGb": 3, "directX": 11, "storageGb": 4},
                "recommended": {"cpuCores": 6, "avx2": true, "ramGb": 16, "gpuComponentIds": ["gpu-rtx-2060"],
                                "vramGb": 8, "directX": 12, "storageGb": 10, "ssd": true}},
               {"os": "macOS", "availability": "Native", "osVersions": "macOS 13 or later", "minOsVersion": 13,
                "appleSiliconOnly": true, "minimum": {"ramGb": 8, "storageGb": 4},
                "notes": "Intel Macs can use version 2."},
               {"os": "Linux", "availability": "Browser", "osVersions": "Any current browser",
                "sourceUrl": "https://example.com/paint-studio/web"}]}
            """;
}
