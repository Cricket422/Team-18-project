package com.groupproject.hardwareapi.service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** The app's idea of "now", to the microsecond like PostgreSQL, for times the app sets itself. */
public final class Clocks {

    private Clocks() {
    }

    public static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
