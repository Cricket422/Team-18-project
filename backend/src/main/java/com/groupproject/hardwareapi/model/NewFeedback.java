package com.groupproject.hardwareapi.model;

/** What's needed to store a new feedback report (status starts as "new", priority as "normal"). */
public record NewFeedback(Long userId, String contactEmail, String category, String computerId, Integer appId,
                          String os, String subject, String message, String pageUrl) {
}
