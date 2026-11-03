package com.groupproject.hardwareapi.dto;

import java.util.List;
import java.util.Map;

/** The allowed values for a hardware entry's coded fields, for building the admin form. */
public record HardwareOptions(List<String> formFactors, List<String> oses, List<String> windowsEditions,
                              List<String> storageTypes, Map<String, String> ramUpgrades,
                              Map<String, String> storageUpgrades, Map<String, String> gpuUpgrades,
                              List<String> wifi, List<String> confidence) {
}
