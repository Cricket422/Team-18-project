package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.AuditRow;

import java.util.List;

/**
 * The admin audit log (app.admin_audit_log). Append-only: there's deliberately no way to change or delete an
 * entry, and in PostgreSQL the website's login isn't allowed to either (04_roles.sql).
 * {@link SqlAuditDao} and {@link InMemoryAuditDao}, checked against each other by AuditDaoContractTest.
 */
public interface AuditDao {

    /** Records an action on an account ({@code targetUserId}) or a hardware submission ({@code submissionId}). */
    AuditRow record(long adminId, String action, Long targetUserId, Long submissionId, String details);

    /**
     * Entries newest first, optionally only about one account, one submission and/or by one admin (null = any).
     */
    List<AuditRow> find(Long targetUserId, Long submissionId, Long adminId, int limit, int offset);

    /** How many entries match (ignoring limit and offset). */
    int count(Long targetUserId, Long submissionId, Long adminId);

    /**
     * The one exception to append-only, for UK GDPR erasure: on entries about a deleted account whose details could
     * hold its personal data (an old name or email from an account edit, a suspension reason), replaces the details
     * with {@link #ERASED_DETAILS}. The account must already be erased. How many entries changed.
     */
    int eraseDetails(long userId);

    /** What erased details are replaced with. */
    String ERASED_DETAILS = "[removed: account deleted]";
}
