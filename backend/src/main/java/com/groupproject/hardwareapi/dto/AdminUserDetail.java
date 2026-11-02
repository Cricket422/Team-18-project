package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * One account for admins: the account, how much it has saved and sent, and the latest admin actions on it.
 *
 * @param history the 20 most recent admin actions on this account, newest first
 */
public record AdminUserDetail(AdminUserSummary account, int savedComputers, int savedApps, int feedbackSent,
                              List<AuditEntry> history) {
}
