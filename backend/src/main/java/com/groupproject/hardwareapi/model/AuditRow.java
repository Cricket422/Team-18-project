package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/**
 * One row of app.admin_audit_log: an admin did something to an account or a hardware or software submission.
 *
 * @param action  suspend, reactivate, role_change, password_reset, account_edit, hardware_create, _update,
 *                _approve, _delete or _export, or software_create, _update, _approve, _delete or _export
 * @param details what changed, e.g. "role user -> admin" (never a password)
 */
public record AuditRow(long auditId, long adminId, String action, Long targetUserId, Long submissionId, String details,
                       OffsetDateTime createdAt) {
}
