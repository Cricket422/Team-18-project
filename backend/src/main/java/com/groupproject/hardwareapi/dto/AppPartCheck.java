package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * How one CPU or GPU, on its own, measures up to one app's requirement for that part.
 *
 * @param verdict     Meets recommended, Meets minimum, Below minimum, Can't tell, No specific requirement,
 *                    Runs in browser, or Not available on this OS
 * @param minimum     the vendor's minimum for this part, in their words (may be null)
 * @param recommended the vendor's recommended part, in their words (may be null)
 * @param minScore    minimum benchmark score (CPU Mark or G3D Mark), when the vendor names a scoreable part
 * @param recScore    recommended benchmark score
 * @param minCores    CPUs: minimum core count
 * @param minVramGb   GPUs: minimum video memory
 * @param recVramGb   GPUs: recommended video memory
 * @param reasons     why it's below minimum, or why we can't tell
 * @param caveats     notes that don't change the verdict
 * @param notChecked  parts of the requirement that can't be checked from the part alone (e.g. DirectX level)
 */
public record AppPartCheck(
        String appName,
        String category,
        String os,
        String verdict,
        String minimum,
        String recommended,
        Integer minScore,
        Integer recScore,
        Integer minCores,
        BigDecimal minVramGb,
        BigDecimal recVramGb,
        List<String> reasons,
        List<String> caveats,
        List<String> notChecked) {
}
