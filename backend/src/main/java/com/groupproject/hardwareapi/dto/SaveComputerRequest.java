package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Body of POST /api/me/computers.
 *
 * @param computerId a catalogue computer, e.g. "C063"
 * @param ramGb      RAM after your own upgrades; leave out if unchanged
 * @param storageGb  storage after your own upgrades; leave out if unchanged
 * @param primary    make this your main computer (your first computer always is)
 */
public record SaveComputerRequest(
        @NotBlank(message = "computerId is required") String computerId,
        @Size(max = 60, message = "must be at most 60 characters") String nickname,
        @Positive(message = "must be more than 0") @DecimalMax(value = "4096", message = "must be at most 4096") BigDecimal ramGb,
        @Positive(message = "must be more than 0") @DecimalMax(value = "100000", message = "must be at most 100000") BigDecimal storageGb,
        Boolean primary) {

    public SaveComputerRequest {
        computerId = computerId == null ? null : computerId.trim().toUpperCase();
        nickname = nickname == null || nickname.isBlank() ? null : nickname.trim();
    }
}
