package com.groupproject.hardwareapi.model;

import java.math.BigDecimal;

/**
 * One row of catalogue.app_requirement: what an app needs on one OS, as the pipeline wrote it. Text fields are the
 * vendor's wording (or, for apps added on the website, wording built by SoftwareText); null = not stated.
 */
public record AppRequirementRow(String os, String availability, String osVersions,
                                String minCpu, BigDecimal minRamGb, String minGpu, BigDecimal minVramGb,
                                BigDecimal minStorageGb,
                                String recCpu, BigDecimal recRamGb, String recGpu, BigDecimal recVramGb,
                                BigDecimal recStorageGb,
                                String notes, String sourceUrl) {
}
