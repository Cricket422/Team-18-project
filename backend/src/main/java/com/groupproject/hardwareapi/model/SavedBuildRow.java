package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;
import java.util.List;

/** A saved PC build (app.saved_build plus its parts), as stored. Parts are in build order: by slot, then position. */
public record SavedBuildRow(long buildId, String name, List<BuildPartRef> parts, OffsetDateTime createdAt,
                            OffsetDateTime updatedAt) {
}
