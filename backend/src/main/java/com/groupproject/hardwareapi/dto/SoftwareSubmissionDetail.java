package com.groupproject.hardwareapi.dto;

import com.groupproject.hardwareapi.model.AppRequirementRow;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * One software submission with its entry and, unless it's imported, every issue stopping approval.
 *
 * @param appId   the app being edited, or for a new app the one it became once imported
 * @param issues  empty = ready to approve
 * @param preview the requirement rows the pipeline will write for this entry, with the CPU and GPU wording built
 *                from the parts chosen (one per OS, as GET /api/admin/software/current shows the catalogue's rows)
 * @param current for an edit, the app's rows in the catalogue now (null for a new app)
 */
public record SoftwareSubmissionDetail(long submissionId, String status, String kind, Integer appId,
                                       SoftwareEntry entry, List<EntryIssue> issues, List<AppRequirementRow> preview,
                                       List<AppRequirementRow> current,
                                       PersonRef createdBy, OffsetDateTime createdAt, PersonRef updatedBy,
                                       OffsetDateTime updatedAt, PersonRef approvedBy, OffsetDateTime approvedAt,
                                       OffsetDateTime importedAt) {
}
