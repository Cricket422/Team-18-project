package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * Whether one app runs on one computer's own OS, and what fails if it doesn't (Q3).
 *
 * @param upgradePath Yes / Possibly / Unknown / No, or null when nothing fails
 * @param issues      the failing or unknown components; empty when the app runs
 */
public record CompatibilityResult(
        String computerId,
        String appName,
        String verdict,
        String detail,
        String upgradePath,
        List<CompatibilityIssue> issues) {
}
