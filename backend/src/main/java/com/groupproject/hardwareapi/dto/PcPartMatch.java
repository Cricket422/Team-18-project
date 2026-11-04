package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * One PC parts search result, checked against the parts already chosen.
 *
 * @param part     the part
 * @param verdict  "works", "check the notes" or "won't work" for this part with the chosen ones; null when nothing
 *                 chosen can be compared with it (e.g. searching cases with only a CPU chosen)
 * @param checks   the checks this part takes part in (other checks between the chosen parts are left out)
 */
public record PcPartMatch(PcPart part, String verdict, List<BuildCheck> checks) {
}
