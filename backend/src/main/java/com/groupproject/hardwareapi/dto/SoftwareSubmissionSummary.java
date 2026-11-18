package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/**
 * One line of the admin's software submission list.
 *
 * @param issueCount 0 = ready to approve (always 0 once imported)
 * @param appId      the app being edited, or for a new app the one it became once imported
 */
public record SoftwareSubmissionSummary(long submissionId, String kind, String appName, Integer appId,
                                        String category, String status, int issueCount, PersonRef createdBy,
                                        OffsetDateTime updatedAt, PersonRef approvedBy, OffsetDateTime approvedAt) {
}
