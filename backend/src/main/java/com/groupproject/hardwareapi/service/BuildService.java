package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;

/** Checking a PC build made of parts from the PC parts data. */
public interface BuildService {

    /**
     * Looks up the parts and runs every compatibility check they allow. Throws InvalidFieldException (400) naming
     * the field if an ID doesn't exist or is a different type of part (e.g. a graphics card given as the CPU).
     */
    BuildCheckResult check(BuildRequest build);
}
