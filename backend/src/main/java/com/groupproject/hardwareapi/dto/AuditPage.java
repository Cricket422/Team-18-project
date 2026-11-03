package com.groupproject.hardwareapi.dto;

import java.util.List;

/** A page of the audit log, newest first. */
public record AuditPage(int total, int limit, int offset, List<AuditEntry> items) {
}
