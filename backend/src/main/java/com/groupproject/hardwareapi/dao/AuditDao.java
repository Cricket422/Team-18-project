package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.AuditRow;

import java.util.List;

/**
 * The admin audit log (app.admin_audit_log). Append-only: there's deliberately no way to change or delete an
 * entry, and in PostgreSQL the website's login isn't allowed to either (04_roles.sql).
 * {@link SqlAuditDao} and {@link InMemoryAuditDao}, checked against each other by AuditDaoContractTest.
 */
public interface AuditDao {

    AuditRow record(long adminId, String action, Long targetUserId, String details);

    /**
     * Entries newest first, optionally only about one account and/or by one admin (null = any).
     */
    List<AuditRow> find(Long targetUserId, Long adminId, int limit, int offset);

    /** How many entries match (ignoring limit and offset). */
    int count(Long targetUserId, Long adminId);
}
