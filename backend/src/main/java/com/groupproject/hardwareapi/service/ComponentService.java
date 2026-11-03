package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.ComponentCheck;
import com.groupproject.hardwareapi.dto.ComponentSummary;

import java.util.List;

/** Finding stand-alone CPUs/GPUs and checking them against software. */
public interface ComponentService {

    /** Parts whose name contains every word of {@code query}; {@code type} is "cpu", "gpu" or null for both. */
    List<ComponentSummary> search(String query, String type, int limit);

    /** Every part, for a pick-from-a-list menu; {@code type} is "cpu", "gpu" or null for both. */
    List<ComponentSummary> listAll(String type);

    /** One part. Throws NotFoundException if there's no such ID. */
    ComponentSummary get(String componentId);

    /**
     * Checks a part against apps on one OS. {@code appNames} empty = every app.
     * Throws NotFoundException for an unknown part, UnknownApplicationsException for unknown app names.
     */
    ComponentCheck checkSoftware(String componentId, String os, List<String> appNames);
}
