package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * One way to upgrade one part of a build.
 *
 * @param action           "replace" (swap the part, or all the RAM) or "add" (keep what's there and add this:
 *                         another RAM kit, another drive, or a graphics card where there's none)
 * @param why              one line, e.g. "G3D Mark 16052 (needs 13366); fits your case and power supply"
 * @param appVerdictAfter  the app's verdict with just this change (another part may still fall short)
 * @param notes            warnings this change brings with it (e.g. a BIOS update first); none are problems
 */
public record BuildUpgradeOption(String action, PcPart part, String why, String appVerdictAfter,
                                 List<BuildCheck> notes) {
}
