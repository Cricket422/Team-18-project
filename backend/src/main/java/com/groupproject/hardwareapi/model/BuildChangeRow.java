package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/** A recorded change to a saved build (a row of app.saved_build_change). */
public record BuildChangeRow(long changeId, OffsetDateTime changedAt, BuildEdit edit) {
}
