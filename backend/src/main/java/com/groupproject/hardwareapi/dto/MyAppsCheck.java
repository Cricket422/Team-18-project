package com.groupproject.hardwareapi.dto;

import java.util.List;
import java.util.Map;

/**
 * Result of GET /api/me/check: every saved app checked against one saved computer.
 *
 * @param summary how many apps got each verdict
 */
public record MyAppsCheck(SavedComputer computer, Map<String, Long> summary, List<AppCheck> apps) {
}
