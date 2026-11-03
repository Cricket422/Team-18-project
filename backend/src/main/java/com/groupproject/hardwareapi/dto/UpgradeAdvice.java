package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * Response of GET /api/computers/{id}/upgrades: what to upgrade so a computer runs an app.
 *
 * @param target         "minimum" or "recommended"
 * @param currentVerdict the computer's verdict for the app today
 * @param message        set when part upgrades can't help (e.g. the app has no version for this OS)
 * @param parts          CPU and GPU advice
 * @param otherIssues    other things that fail today (RAM, storage, OS version...), with their own upgrade notes
 */
public record UpgradeAdvice(
        String computerId,
        String computerName,
        String appName,
        String os,
        String target,
        String currentVerdict,
        String message,
        List<PartUpgrade> parts,
        List<CompatibilityIssue> otherIssues) {
}
