package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Body of PUT /api/me/computers/{id}: replaces the nickname and upgrades. A field left out (or null) means
 * "no nickname" or "as shipped".
 */
public record UpdateComputerRequest(
        @Size(max = 60, message = "must be at most 60 characters") String nickname,
        @Positive(message = "must be more than 0") @DecimalMax(value = "4096", message = "must be at most 4096") BigDecimal ramGb,
        @Positive(message = "must be more than 0") @DecimalMax(value = "100000", message = "must be at most 100000") BigDecimal storageGb) {

    public UpdateComputerRequest {
        nickname = nickname == null || nickname.isBlank() ? null : nickname.trim();
    }
}
