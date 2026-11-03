package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.hardware_submission.
 *
 * @param entryJson  the HardwareEntry as JSON (the service converts it)
 * @param status     draft, approved or imported
 * @param computerId the catalogue computer it became, once imported
 */
public record SubmissionRow(long submissionId, String model, String entryJson, String status, long createdBy,
                            OffsetDateTime createdAt, long updatedBy, OffsetDateTime updatedAt, Long approvedBy,
                            OffsetDateTime approvedAt, String computerId, OffsetDateTime importedAt) {

    public static final String DRAFT = "draft";
    public static final String APPROVED = "approved";
    public static final String IMPORTED = "imported";
}
