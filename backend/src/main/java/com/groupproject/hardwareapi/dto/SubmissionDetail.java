package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * One hardware submission with its entry and, unless it's imported, every issue stopping approval.
 *
 * @param issues empty = ready to approve
 */
public record SubmissionDetail(long submissionId, String status, HardwareEntry entry, List<EntryIssue> issues,
                               PersonRef createdBy, OffsetDateTime createdAt, PersonRef updatedBy,
                               OffsetDateTime updatedAt, PersonRef approvedBy, OffsetDateTime approvedAt,
                               String computerId, OffsetDateTime importedAt) {
}
