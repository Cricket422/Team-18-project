package com.groupproject.hardwareapi.dao;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Helpers both {@link PcPartDao} implementations use, so they return identical values. */
final class PcParts {

    private PcParts() {
    }

    /** 300.00 -> 300 and 267.10 -> 267.1, so the database's and the sample file's numbers compare equal. */
    static BigDecimal plain(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0, RoundingMode.UNNECESSARY) : stripped;
    }
}
