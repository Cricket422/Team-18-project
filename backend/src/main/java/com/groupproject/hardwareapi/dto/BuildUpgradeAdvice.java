package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * Response of POST /api/pc-builds/upgrades and GET /api/me/builds/{id}/upgrades: what to upgrade in a build so it
 * runs one app at the target level.
 *
 * @param verdictNow  the app's verdict on the build as it is
 * @param parts       the CPU, graphics, RAM and storage, each with whether it needs upgrading and the options
 * @param message     one line summing it up, e.g. "Upgrade the graphics card and the RAM to meet ..."
 */
public record BuildUpgradeAdvice(String appName, String os, String target, String verdictNow,
                                 List<BuildPartUpgrade> parts, String message) {
}
