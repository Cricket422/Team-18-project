package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildSoftwareCheck;
import com.groupproject.hardwareapi.dto.BuildSoftwareRequest;

/** What software a PC build (from the PC parts data) can run. */
public interface BuildSoftwareService {

    /**
     * Checks the build against every app (or the ones named) on one OS. The build needs a CPU; without a graphics
     * card, the CPU's built-in graphics are used when they have a benchmark. Throws InvalidFieldException (400) for
     * a missing CPU or a bad part ID, and UnknownApplicationsException (400) for app names not in the catalogue.
     */
    BuildSoftwareCheck check(BuildSoftwareRequest request);
}
