package com.groupproject.hardwareapi.model;

/**
 * What the admin user list is filtered on. Null means "any".
 *
 * @param query  part of an email address or display name, ignoring case
 * @param active true = active accounts only, false = closed or suspended only
 */
public record UserFilter(String query, String role, Boolean active, int limit, int offset) {
}
