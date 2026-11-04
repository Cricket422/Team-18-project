package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Objects;

/**
 * A PC build to check: part IDs from the PC parts search. Every part is optional, and a check only runs when both
 * the parts it compares are given, so {"cpu": ..., "motherboard": ...} answers "will this CPU work in my board?".
 *
 * @param ram      one or more RAM kits
 * @param pcCase   sent as "case" in JSON
 * @param storage  any number of drives
 */
public record BuildRequest(
        String cpu,
        String motherboard,
        @Size(max = 4, message = "at most 4 RAM kits") List<String> ram,
        String gpu,
        String psu,
        @JsonProperty("case") String pcCase,
        String cooler,
        @Size(max = 12, message = "at most 12 drives") List<String> storage) {

    public BuildRequest {
        ram = ram == null ? List.of() : ram.stream().filter(Objects::nonNull).toList();
        storage = storage == null ? List.of() : storage.stream().filter(Objects::nonNull).toList();
    }
}
