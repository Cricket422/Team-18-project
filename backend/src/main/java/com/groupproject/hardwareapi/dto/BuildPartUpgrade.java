package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * Whether one part of a build needs upgrading for the app, and how.
 *
 * @param slot            "cpu", "gpu", "ram" or "storage" (the parts apps have requirements for)
 * @param verdictNow      this part's verdict for the app today
 * @param needs           what the target asks of this part, e.g. "CPU Mark 17416+, 4+ cores"; null if nothing
 * @param upgradeNeeded   false when this part already reaches the target
 * @param options         the least powerful upgrades that are enough and fit the rest of the build, best first
 * @param note            why there are no options, or something to know about them; null otherwise
 */
public record BuildPartUpgrade(String slot, String verdictNow, String needs, boolean upgradeNeeded,
                               List<BuildUpgradeOption> options, String note) {
}
