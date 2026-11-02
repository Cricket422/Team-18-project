package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/**
 * One hardware submission in the admin list.
 *
 * @param status     draft, approved or imported
 * @param issueCount how many problems stop it being approved (0 = ready); not re-checked once imported
 * @param computerId the catalogue computer it became, once imported
 */
public record SubmissionSummary(long submissionId, String brand, String model, String status, int issueCount,
                                PersonRef createdBy, OffsetDateTime updatedAt, PersonRef approvedBy,
                                OffsetDateTime approvedAt, String computerId) {
}
