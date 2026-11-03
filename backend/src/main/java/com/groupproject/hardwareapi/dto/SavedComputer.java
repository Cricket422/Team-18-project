package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * A computer the user owns, with its catalogue details.
 *
 * @param stockRamGb the RAM it shipped with
 * @param ramGb      the RAM it has now: the user's upgrade if they recorded one, otherwise the stock amount
 * @param storageGb  storage after the user's upgrade, or null if they haven't recorded one
 */
public record SavedComputer(long userComputerId, String computerId, String brand, String model, int year,
                            String formFactor, String os, String nickname, BigDecimal stockRamGb, BigDecimal ramGb,
                            BigDecimal storageGb, boolean primary, OffsetDateTime addedAt) {
}
