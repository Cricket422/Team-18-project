package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/**
 * One admin action, e.g. {"action": "role_change", "details": "role user -> admin", ...}.
 *
 * @param target       the account acted on, if any
 * @param submissionId the hardware submission acted on, if any
 */
public record AuditEntry(long auditId, String action, PersonRef admin, PersonRef target, Long submissionId, String details,
                         OffsetDateTime createdAt) {
}
