package com.groupproject.hardwareapi.model;

import java.math.BigDecimal;

/** A computer's CPU and GPU, and how they can be upgraded. Internal: used for upgrade suggestions. */
public record ComputerParts(
        String computerId,
        String brand,
        String model,
        String formFactor,
        String os,
        String cpuName,
        Integer cpuCores,
        Integer cpuMark,
        String gpuName,
        String gpuType,
        BigDecimal vramGb,        // null = integrated graphics
        Integer g3dMark,          // null for Apple GPUs
        String cpuUpgrade,        // e.g. "Socketed: LGA1151 (Intel 8th–9th gen)" or "Soldered (not upgradeable)"
        String gpuUpgrade) {      // e.g. "Full-height PCIe x16 slot" or "Built in (not upgradeable)"
}
