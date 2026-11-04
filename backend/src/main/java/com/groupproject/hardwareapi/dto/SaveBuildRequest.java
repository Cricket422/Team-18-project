package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of POST and PUT /api/me/builds: a name plus the same part fields as POST /api/pc-builds/check. At least one
 * part is needed; a PUT replaces the name and every part.
 */
public record SaveBuildRequest(
        @NotBlank(message = "give the build a name") @Size(max = 60, message = "must be at most 60 characters")
        String name,
        String cpu,
        String motherboard,
        @Size(max = 4, message = "at most 4 RAM kits") List<String> ram,
        String gpu,
        String psu,
        @JsonProperty("case") String pcCase,
        String cooler,
        @Size(max = 12, message = "at most 12 drives") List<String> storage) {

    public BuildRequest build() {
        return new BuildRequest(cpu, motherboard, ram, gpu, psu, pcCase, cooler, storage);
    }
}
