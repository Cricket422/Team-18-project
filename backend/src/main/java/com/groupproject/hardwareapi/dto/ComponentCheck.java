package com.groupproject.hardwareapi.dto;

import java.util.List;
import java.util.Map;

/**
 * Response of GET /api/components/{id}/software: one part checked against apps on one OS.
 *
 * @param summary how many apps got each verdict, best verdict first
 * @param apps    one entry per app
 */
public record ComponentCheck(
        ComponentSummary component,
        String os,
        Map<String, Integer> summary,
        List<AppPartCheck> apps) {
}
