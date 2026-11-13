package com.groupproject.hardwareapi.dto;

import java.util.List;

/** One page of software submissions; {@code total} counts every match. */
public record SoftwareSubmissionPage(int total, int limit, int offset, List<SoftwareSubmissionSummary> items) {
}
