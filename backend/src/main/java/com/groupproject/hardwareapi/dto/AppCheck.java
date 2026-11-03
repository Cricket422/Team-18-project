package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * One saved app checked against the user's computer.
 *
 * @param verdict        the verdict for this computer as the user has it (with their RAM/storage upgrades)
 * @param stockVerdict   the verdict for the computer as shipped
 * @param issues         what still fails or can't be checked
 * @param fixedByUpgrades failures the user's own RAM or storage upgrades have already fixed
 */
public record AppCheck(String appName, String verdict, String stockVerdict, String detail, String upgradePath,
                       List<CompatibilityIssue> issues, List<CompatibilityIssue> fixedByUpgrades) {
}
