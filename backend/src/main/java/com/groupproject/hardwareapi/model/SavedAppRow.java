package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/** One row of app.user_app: an app a user wants to run. */
public record SavedAppRow(int appId, OffsetDateTime addedAt) {
}
