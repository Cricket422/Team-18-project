package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * Response of POST /api/recommendations/pc-build.
 *
 * @param needs        what the apps need together
 * @param builds       one build per CPU maker that can meet the needs (none if no CPU or card in the data is enough)
 * @param notPossible  apps no PC build can run, with why (e.g. not on this OS, or Apple silicon only)
 * @param notes        about the whole answer, e.g. how parts were chosen and what couldn't be done
 */
public record PcBuildRecommendation(String os, String target, BuildNeeds needs, List<PcBuildSuggestion> builds,
                                    List<String> notPossible, List<String> notes) {
}
