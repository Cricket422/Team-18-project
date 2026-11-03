package com.groupproject.hardwareapi.dto;

import java.util.List;

/** A page of the admin user list. {@code total} counts every match. */
public record AdminUserPage(int total, int limit, int offset, List<AdminUserSummary> items) {
}
