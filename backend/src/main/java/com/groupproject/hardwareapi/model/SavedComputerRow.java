package com.groupproject.hardwareapi.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * One row of app.user_computer: a computer a user owns.
 *
 * @param ramGb     RAM after the user's own upgrades; null = as shipped
 * @param storageGb storage after the user's own upgrades; null = as shipped
 */
public record SavedComputerRow(long userComputerId, String computerId, String nickname, BigDecimal ramGb,
                               BigDecimal storageGb, boolean primary, OffsetDateTime addedAt) {
}
