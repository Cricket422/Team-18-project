package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * The file the pipeline imports (GET /api/admin/software/export): every approved software submission that still
 * passes every check. Save it as pipeline_source/software/submissions/software-YYYY-MM-DD.json and run the pipeline.
 *
 * @param skipped approved submissions left out because they no longer pass (e.g. the app has since been added
 *                another way); fix them and approve again
 */
public record SoftwareExport(int formatVersion, OffsetDateTime exportedAt, String exportedBy,
                             List<Item> submissions, List<Skipped> skipped) {

    /**
     * @param partNames every CPU and GPU the entry picks, by component ID, with the names the pipeline's benchmark
     *                  tables use (cpu_benchmarks.csv / gpu_benchmarks.csv)
     */
    public record Item(long submissionId, String kind, Integer appId, String approvedBy, OffsetDateTime approvedAt,
                       Map<String, String> partNames, SoftwareEntry entry) {
    }

    public record Skipped(long submissionId, String appName, List<EntryIssue> issues) {
    }
}
