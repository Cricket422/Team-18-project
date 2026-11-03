package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /api/me/apps. Use the exact name from GET /api/applications. */
public record SaveAppRequest(@NotBlank(message = "appName is required") String appName) {

    public SaveAppRequest {
        appName = appName == null ? null : appName.trim();
    }
}
