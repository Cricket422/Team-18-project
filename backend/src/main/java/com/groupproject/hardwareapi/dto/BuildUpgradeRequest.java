package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of POST /api/pc-builds/upgrades: a build (as in POST /api/pc-builds/check; a CPU is required) and the app it
 * should run.
 *
 * @param app     the exact app name, as listed by GET /api/applications
 * @param target  "minimum" (the default: just run it) or "recommended" (run it well)
 * @param os      "Windows" (the default) or "Linux"
 * @param limit   suggestions per part, 1-10 (default 3)
 */
public record BuildUpgradeRequest(
        String cpu,
        String motherboard,
        @Size(max = 4, message = "at most 4 RAM kits") List<String> ram,
        String gpu,
        String psu,
        @JsonProperty("case") String pcCase,
        String cooler,
        @Size(max = 12, message = "at most 12 drives") List<String> storage,
        @NotBlank(message = "choose an app") String app,
        @Pattern(regexp = "minimum|recommended", message = "must be minimum or recommended") String target,
        @Pattern(regexp = "Windows|Linux", message = "must be Windows or Linux (a self-built PC can't run macOS)")
        String os,
        @Min(value = 1, message = "limit must be at least 1") @Max(value = 10, message = "limit must be at most 10")
        Integer limit) {

    public BuildUpgradeRequest {
        target = target == null || target.isBlank() ? "minimum" : target;
        os = os == null || os.isBlank() ? "Windows" : os;
        limit = limit == null ? 3 : limit;
    }

    public BuildRequest build() {
        return new BuildRequest(cpu, motherboard, ram, gpu, psu, pcCase, cooler, storage);
    }
}
