package com.groupproject.hardwareapi.dto;

import java.util.List;

/** The allowed values for the software form's coded fields (GET /api/admin/software/options). */
public record SoftwareOptions(List<String> kinds, List<String> categories, List<String> appTypes, List<String> oses,
                              List<String> availabilities, List<Integer> directXVersions) {
}
