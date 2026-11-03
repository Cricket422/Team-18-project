package com.groupproject.hardwareapi.exception;

import java.util.List;

/** A recommendation request named apps that aren't in the catalogue. Becomes a 400 listing them. */
public class UnknownApplicationsException extends RuntimeException {

    private final List<String> unknownApps;

    public UnknownApplicationsException(List<String> unknownApps) {
        super("Unknown app name(s): " + String.join(", ", unknownApps)
                + ". Use the exact names from GET /api/applications.");
        this.unknownApps = List.copyOf(unknownApps);
    }

    public List<String> getUnknownApps() {
        return unknownApps;
    }
}
