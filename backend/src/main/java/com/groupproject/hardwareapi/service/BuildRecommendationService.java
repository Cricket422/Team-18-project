package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.PcBuildRecommendation;
import com.groupproject.hardwareapi.dto.PcBuildRecommendationRequest;

/** Suggesting a PC to build, from the PC parts data, for the software a user wants to run. */
public interface BuildRecommendationService {

    /**
     * One build per CPU maker (or just the one asked for), each made of the least powerful parts that are enough and
     * checked like any PC builder build. Throws UnknownApplicationsException (400) for app names not in the catalogue.
     */
    PcBuildRecommendation recommend(PcBuildRecommendationRequest request);
}
