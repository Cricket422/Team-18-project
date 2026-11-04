package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/**
 * One entry in a saved build's history (GET /api/me/builds/{id}/history).
 *
 * @param change   "created", "renamed", "added", "removed" or "replaced" (e.g. an upgrade)
 * @param slot     the part type for part changes ("gpu", "ram", ...); null otherwise
 * @param oldPart  the part that came out (removed or replaced); null otherwise
 * @param newPart  the part that went in (added or replaced); null otherwise
 * @param oldName  the build's name before a rename
 * @param newName  the build's name when created or renamed
 * @param summary  one line for the user, e.g. "Graphics card: ASUS Dual RTX 4070 replaced Asus STRIX RTX 2070"
 */
public record BuildChange(long changeId, OffsetDateTime changedAt, String change, String slot, PartName oldPart,
                          PartName newPart, String oldName, String newName, String summary) {

    /** A part's ID and name (enough for a history line; GET /api/pc-parts/{id} has the rest). */
    public record PartName(String partId, String name, boolean active) { }
}
