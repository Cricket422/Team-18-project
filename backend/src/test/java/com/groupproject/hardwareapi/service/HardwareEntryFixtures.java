package com.groupproject.hardwareapi.service;

/** Example hardware entries shared by the tests. */
public final class HardwareEntryFixtures {

    private HardwareEntryFixtures() {
    }

    /** A complete, valid laptop entry (parts from the sample catalogue), as JSON. */
    public static final String VALID_LAPTOP = """
            {"brand": "Dell", "model": "Latitude 7490 (i5-8350U, 16 GB, 256 GB)", "year": 2018, "formFactor": "laptop",
             "os": "Windows", "windowsEdition": "Pro", "osVersionMax": 11, "cpuComponentId": "cpu-i5-8350u",
             "boostGhz": 3.6, "ramGb": 16, "storageGb": 256, "storageType": "NVMe SSD",
             "source": "https://www.dell.com/support/manuals/latitude-7490",
             "upgrades": {"ram": "2", "ramMaxGb": 32, "storage": "M2", "gpu": "N", "cpu": "N"},
             "features": {"displayIn": 14.0, "batteryWh": 60, "batteryClaimedHours": 12,
                          "ports": {"usbC": 1, "thunderbolt": 1, "usbA": 3, "hdmi": 1, "displayPort": 0,
                                    "ethernet": 1, "sdCard": 1, "headphone": 1},
                          "wifi": "Wi-Fi 5", "bluetooth": 4.2, "confidence": "high",
                          "sources": ["https://www.notebookcheck.net/latitude-7490-review"]}}""";
}
