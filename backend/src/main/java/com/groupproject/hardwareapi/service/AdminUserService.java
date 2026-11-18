package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AdminEditUserRequest;
import com.groupproject.hardwareapi.dto.AdminUserDetail;
import com.groupproject.hardwareapi.dto.AdminUserPage;
import com.groupproject.hardwareapi.dto.AuditPage;
import com.groupproject.hardwareapi.dto.PasswordResetResponse;
import com.groupproject.hardwareapi.model.UserFilter;

/**
 * Admins managing accounts. Every change is written to the audit log in the same transaction. Rules:
 * <ul>
 *   <li>no action on your own account (use your account settings);</li>
 *   <li>another admin can only be demoted: suspending them, resetting their password or editing them needs that
 *       first, so one admin can't quietly take over another's account;</li>
 *   <li>the last active admin can't be demoted or suspended;</li>
 *   <li>changing someone's role, email or password, or suspending them, ends their current logins;</li>
 *   <li>a deleted account can't be changed any more (409).</li>
 * </ul>
 * A change that changes nothing (e.g. suspending a suspended account) is accepted and not logged.
 */
public interface AdminUserService {

    AdminUserPage users(UserFilter filter);

    /** @throws com.groupproject.hardwareapi.exception.NotFoundException if there's no such account */
    AdminUserDetail user(long userId);

    AdminUserDetail suspend(long adminId, long userId, String reason);

    AdminUserDetail reactivate(long adminId, long userId);

    AdminUserDetail changeRole(long adminId, long userId, String role);

    /** Sets a random temporary password and returns it (the only time it's shown). */
    PasswordResetResponse resetPassword(long adminId, long userId);

    AdminUserDetail edit(long adminId, long userId, AdminEditUserRequest request);

    /**
     * Deletes the account permanently, e.g. when the person asks by email (UK GDPR erasure, see AccountErasure), and
     * records it in the audit log by account ID only. Deleting an already deleted account changes nothing.
     */
    AdminUserDetail delete(long adminId, long userId);

    /** The audit log, newest first, optionally only about one account, one hardware submission or by one admin. */
    AuditPage audit(Long targetUserId, Long submissionId, Long byAdminId, int limit, int offset);
}
