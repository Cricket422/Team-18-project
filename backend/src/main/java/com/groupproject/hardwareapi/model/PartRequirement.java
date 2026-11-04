package com.groupproject.hardwareapi.model;

import java.math.BigDecimal;

/**
 * What one app needs from a CPU, a GPU, RAM and storage on one operating system (app_requirement + part_requirement).
 * Internal: used by the part checks and upgrade suggestions, never returned as-is. Null = not stated.
 */
public record PartRequirement(
        String appName,
        String category,
        String os,
        String availability,
        String minCpuText,
        String recCpuText,
        String minGpuText,
        String recGpuText,
        Integer minCpuScore,
        Integer recCpuScore,
        Integer minCpuCores,
        BigDecimal minCpuGhz,
        Boolean requiresAvx2,
        Boolean requiresSse42,
        Boolean requiresVirtualisation,
        Boolean requiresAppleSilicon,
        Boolean recRequiresAppleSilicon,
        Integer minGpuScore,
        Integer recGpuScore,
        BigDecimal minVramGb,
        BigDecimal recVramGb,
        Boolean minVramSharedOk,
        Boolean recVramSharedOk,
        BigDecimal minDirectx,
        BigDecimal minOpengl,
        Boolean requiresVulkan13,
        Boolean requiresMetal,
        Boolean requiresCertifiedGpu,
        BigDecimal minRamGb,
        BigDecimal recRamGb,
        BigDecimal minStorageGb,
        BigDecimal recStorageGb) {
}
