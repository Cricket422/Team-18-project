package com.groupproject.hardwareapi.dto;

/**
 * One component that stops an app running (or can't be checked).
 *
 * @param issueType fail or unknown
 * @param component os_version, os_edition, architecture, cpu, ram, gpu or storage
 */
public record CompatibilityIssue(
        String issueType,
        String component,
        String problem,
        String required,
        String computerHas,
        String upgradePossible,
        String upgradeNote) {
}
