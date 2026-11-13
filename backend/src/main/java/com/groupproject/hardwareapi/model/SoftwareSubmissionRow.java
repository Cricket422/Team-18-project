package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.software_submission.
 *
 * @param kind      new (add an app) or edit (replace an existing app's requirements)
 * @param appId     the catalogue app: the one being edited, or for a new app the one it became once imported
 * @param entryJson the SoftwareEntry as JSON (the service converts it)
 * @param status    draft, approved or imported (the same constants as {@link SubmissionRow})
 */
public record SoftwareSubmissionRow(long submissionId, String kind, String appName, Integer appId, String entryJson,
                                    String status, long createdBy, OffsetDateTime createdAt, long updatedBy,
                                    OffsetDateTime updatedAt, Long approvedBy, OffsetDateTime approvedAt,
                                    OffsetDateTime importedAt) {

    public static final String NEW = "new";
    public static final String EDIT = "edit";
}
