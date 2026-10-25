package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;

/** One result of a hardware search (Q4). */
public record ComputerSummary(
        String computerId,
        String brand,
        String model,
        int year,
        String formFactor,
        String os,
        BigDecimal ramGb,
        String ramUpgrade) {
}
