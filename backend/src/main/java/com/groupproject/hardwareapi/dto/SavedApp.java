package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/** An app the user wants to run. */
public record SavedApp(int appId, String appName, String category, OffsetDateTime addedAt) {
}
