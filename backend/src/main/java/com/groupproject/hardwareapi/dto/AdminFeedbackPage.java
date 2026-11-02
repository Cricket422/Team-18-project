package com.groupproject.hardwareapi.dto;

import java.util.List;

/** A page of the admin feedback queue. {@code total} counts every match, so a page can show "21–40 of 57". */
public record AdminFeedbackPage(int total, int limit, int offset, List<AdminFeedbackSummary> items) {
}
