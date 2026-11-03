package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Upgrade advice for one part (CPU or GPU) of a computer, for one app.
 *
 * @param component       "cpu" or "gpu"
 * @param requiredScore   benchmark score needed for the chosen target (null = the app sets no score)
 * @param requiredVramGb  GPUs: video memory needed (null = not stated)
 * @param requirement     the vendor's wording for this part
 * @param needsUpgrade    true if the current part falls short of the target
 * @param upgradePossible Yes, Possibly, No, or Not needed
 * @param upgradeNote     what limits the upgrade (e.g. "Low-profile PCIe cards only", "Socketed: LGA1151 ...")
 * @param suggestions     parts that would meet the target, least powerful first (so you don't overbuy)
 */
public record PartUpgrade(
        String component,
        String currentName,
        Integer currentScore,
        BigDecimal currentVramGb,
        Integer requiredScore,
        BigDecimal requiredVramGb,
        String requirement,
        boolean needsUpgrade,
        String upgradePossible,
        String upgradeNote,
        List<ComponentSummary> suggestions) {
}
