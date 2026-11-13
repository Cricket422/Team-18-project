package com.groupproject.hardwareapi.model;

import java.util.Set;

/**
 * What the admin feedback queue is filtered on. Null or empty means "any".
 *
 * @param statuses       e.g. {new, in_review}; empty = every status
 * @param assigneeId     only reports assigned to this admin
 * @param unassignedOnly only reports nobody is handling
 * @param privacyCheckOnly only reports from deleted accounts that still need an admin's privacy check
 */
public record FeedbackFilter(Set<String> statuses, String priority, String category, Long assigneeId,
                             boolean unassignedOnly, boolean privacyCheckOnly, int limit, int offset) {

    public static final Set<String> ALL_STATUSES = Set.of("new", "in_review", "resolved", "dismissed");
    public static final Set<String> OPEN_STATUSES = Set.of("new", "in_review");
}
