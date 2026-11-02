package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/** One admin action, e.g. {"action": "role_change", "details": "role user -> admin", ...}. */
public record AuditEntry(long auditId, String action, PersonRef admin, PersonRef target, String details,
                         OffsetDateTime createdAt) {
}
