package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

/**
 * Body of POST /api/recommendations/by-hardware (query Q4). Every filter is optional:
 * leave it out (or send null / an empty list) for "no preference".
 *
 * <pre>{ "brands": ["Dell", "HP"], "oses": ["Windows"], "formFactors": ["laptop"], "minRamGb": 16 }</pre>
 */
public record HardwareSearchRequest(
        List<@NotBlank String> brands,

        List<@NotBlank @Pattern(regexp = "Windows|macOS", message = "must be Windows or macOS") String> oses,

        List<@NotBlank @Pattern(regexp = "laptop|desktop", message = "must be laptop or desktop") String> formFactors,

        @Positive(message = "must be more than 0")
        BigDecimal minRamGb,

        @Min(1) @Max(50)
        Integer limit) {

    /** Null lists become empty lists, so the rest of the code only has one "no filter" case. */
    public HardwareSearchRequest {
        brands = brands == null ? List.of() : brands;
        oses = oses == null ? List.of() : oses;
        formFactors = formFactors == null ? List.of() : formFactors;
    }

    public int limitOrDefault() {
        return limit == null ? 5 : limit;
    }
}
