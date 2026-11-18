package com.groupproject.hardwareapi.model;

import java.util.List;

/**
 * An application in the catalogue with its requirements, one row per OS (catalogue.application and
 * catalogue.app_requirement). Used by the admin software pages to pre-fill an edit and to spot when the pipeline
 * has applied one.
 */
public record CatalogueApp(int appId, String appName, String category, boolean active,
                           List<AppRequirementRow> requirements) {
}
