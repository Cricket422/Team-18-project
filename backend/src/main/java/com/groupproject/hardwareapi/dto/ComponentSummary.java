package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;

/**
 * A stand-alone CPU or GPU.
 *
 * @param componentId    stable ID built from the name, e.g. "gpu-rtx-3060"
 * @param componentType  "cpu" or "gpu"
 * @param segment        CPU: Desktop, Laptop / low-power, Apple silicon, Arm (Windows);
 *                       GPU: Discrete, Laptop, Integrated, Workstation
 * @param score          PassMark CPU Mark (CPUs) or G3D Mark (GPUs): higher is faster
 * @param cores          CPUs only
 * @param threads        CPUs only
 * @param vramGb         GPUs only; null for integrated graphics (shared memory)
 * @param integratedGpu  CPUs only: the built-in graphics, if any
 */
public record ComponentSummary(
        String componentId,
        String componentType,
        String name,
        String brand,
        String segment,
        int score,
        Integer cores,
        Integer threads,
        BigDecimal vramGb,
        String integratedGpu) {
}
