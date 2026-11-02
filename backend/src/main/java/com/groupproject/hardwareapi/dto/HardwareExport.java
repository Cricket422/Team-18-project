package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * The file the pipeline imports (GET /api/admin/hardware/export): every approved submission that still passes every
 * check, with the CPU and GPU given by name as the pipeline's benchmark tables use them. Save it as
 * pipeline_source/computers/submissions/approved-YYYY-MM-DD.json and run the pipeline.
 *
 * @param skipped approved submissions left out because they no longer pass (e.g. the model has since been added
 *                to the catalogue another way); fix them and approve again
 */
public record HardwareExport(int formatVersion, OffsetDateTime exportedAt, String exportedBy,
                             List<Item> submissions, List<Skipped> skipped) {

    /** @param cpuName / gpuName the parts' names in cpu_benchmarks.csv / gpu_benchmarks.csv (gpuName null = built in) */
    public record Item(long submissionId, String approvedBy, OffsetDateTime approvedAt, String cpuName, String gpuName,
                       HardwareEntry entry) {
    }

    public record Skipped(long submissionId, String model, List<EntryIssue> issues) {
    }
}
