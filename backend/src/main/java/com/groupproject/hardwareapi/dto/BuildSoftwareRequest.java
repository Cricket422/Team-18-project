package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A PC build (the same fields as {@link BuildRequest}; a CPU is required) plus which software to check it against.
 *
 * @param os    "Windows" (the default) or "Linux": a self-built PC can't run macOS
 * @param apps  exact app names, or empty for every app
 */
public record BuildSoftwareRequest(
        String cpu,
        String motherboard,
        @Size(max = 4, message = "at most 4 RAM kits") List<String> ram,
        String gpu,
        String psu,
        @JsonProperty("case") String pcCase,
        String cooler,
        @Size(max = 12, message = "at most 12 drives") List<String> storage,
        @Pattern(regexp = "Windows|Linux", message = "must be Windows or Linux (a self-built PC can't run macOS)")
        String os,
        @Size(max = 30, message = "choose at most 30 apps") List<String> apps) {

    public BuildSoftwareRequest {
        os = os == null || os.isBlank() ? "Windows" : os;
        apps = apps == null ? List.of() : apps;
    }

    public BuildRequest build() {
        return new BuildRequest(cpu, motherboard, ram, gpu, psu, pcCase, cooler, storage);
    }
}
