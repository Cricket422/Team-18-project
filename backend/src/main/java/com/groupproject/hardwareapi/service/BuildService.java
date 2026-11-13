package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.dto.PcPartMatch;
import com.groupproject.hardwareapi.dto.PcPartPage;

/** "Build your own PC": finding parts in the PC parts data and checking how they fit together. */
public interface BuildService {

    /**
     * Looks up the parts and runs every compatibility check they allow. Throws InvalidFieldException (400) naming
     * the field if an ID doesn't exist or is a different type of part (e.g. a graphics card given as the CPU).
     */
    BuildCheckResult check(BuildRequest build);

    /** Looks up every part in the build, with the same errors as {@link #check}. */
    BuildChecks.Parts lookUp(BuildRequest build);

    /** One part, including retired ones. Throws NotFoundException (404) if there is no such part. */
    PcPart get(String partId);

    /**
     * Parts of one type whose maker and name contain every word of {@code q} (blank = all), each checked against
     * the parts in {@code chosen} as if it took that slot: a motherboard result replaces a chosen motherboard, and a
     * RAM or storage result is checked as the only RAM kit or drive. Parts that won't work are left out unless
     * {@code showAll}. The "has graphics" check is left out, since a graphics card can still be added.
     * Throws InvalidFieldException (400) for a chosen ID that doesn't exist or is the wrong type.
     */
    PcPartPage search(String partType, String q, BuildRequest chosen, boolean showAll, int limit, int offset);

    /**
     * One part checked against {@code build} as if it took its slot, by the same rule as {@link #search} (and,
     * unlike it, returned even when it won't work). Throws InvalidFieldException (400) for a bad ID in the build.
     */
    PcPartMatch fit(PcPart part, BuildRequest build);
}
