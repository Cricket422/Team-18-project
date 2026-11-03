package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;

/**
 * One computer, as returned by the hardware search (Q4) and GET /api/computers/{id}.
 *
 * @param features screen, battery, ports and wireless; null if the catalogue has none recorded for it
 */
public record ComputerSummary(
        String computerId,
        String brand,
        String model,
        int year,
        String formFactor,
        String os,
        BigDecimal ramGb,
        String ramUpgrade,
        BigDecimal storageGb,
        String storageType,
        ComputerFeatures features) {

    /** The original eight fields only (storage and features unknown). Kept so older code still compiles. */
    public ComputerSummary(String computerId, String brand, String model, int year, String formFactor, String os,
                           BigDecimal ramGb, String ramUpgrade) {
        this(computerId, brand, model, year, formFactor, os, ramGb, ramUpgrade, null, null, null);
    }
}
