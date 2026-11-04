package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * A saved PC build. The check is worked out fresh every time it's read, so it uses the current rules and data.
 *
 * @param check         the build check: verdict, every check, what's missing, and the parts themselves
 * @param retiredParts  names of parts a newer data release dropped (no longer sold new); empty normally
 */
public record SavedBuild(long buildId, String name, BuildCheckResult check, List<String> retiredParts,
                         OffsetDateTime createdAt, OffsetDateTime updatedAt) {
}
