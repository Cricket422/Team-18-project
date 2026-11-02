package com.groupproject.hardwareapi.dto;

/** One reason a hardware entry can't be approved yet, e.g. {"field": "features.batteryWh", "message": "..."}. */
public record EntryIssue(String field, String message) {
}
