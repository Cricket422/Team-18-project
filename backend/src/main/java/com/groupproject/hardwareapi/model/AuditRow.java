package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.admin_audit_log: an admin did something to an account.
 *
 * @param action  suspend, reactivate, role_change, password_reset or account_edit
 * @param details what changed, e.g. "role user -> admin" (never a password)
 */
public record AuditRow(long auditId, long adminId, String action, Long targetUserId, String details,
                       OffsetDateTime createdAt) {
}
