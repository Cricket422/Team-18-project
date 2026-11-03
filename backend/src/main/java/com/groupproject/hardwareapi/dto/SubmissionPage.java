package com.groupproject.hardwareapi.dto;

import java.util.List;

/** A page of hardware submissions, most recently changed first. */
public record SubmissionPage(int total, int limit, int offset, List<SubmissionSummary> items) {
}
