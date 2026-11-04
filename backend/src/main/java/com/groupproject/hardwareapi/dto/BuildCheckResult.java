package com.groupproject.hardwareapi.dto;

import java.util.List;
import java.util.Map;

/**
 * The answer for a whole build.
 *
 * @param verdict  "works", "check the notes" (a warning or a check that couldn't be done) or "won't work"
 * @param checks   every check the chosen parts allowed, in a fixed order
 * @param missing  parts a complete build still needs, e.g. "psu" or "cooler (unless the CPU comes with one)"
 * @param parts    the parts checked, by the field they were given in ("cpu", "ram", ...)
 */
public record BuildCheckResult(String verdict, List<BuildCheck> checks, List<String> missing,
                               Map<String, List<PcPart>> parts) {
}
