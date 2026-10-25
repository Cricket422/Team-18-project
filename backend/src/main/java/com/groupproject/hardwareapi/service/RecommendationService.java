package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import com.groupproject.hardwareapi.dto.SoftwareRecommendationRequest;

import java.util.List;

/** Finds computers for a user, from either the software they want to run or the hardware they want. */
public interface RecommendationService {

    /** Computers that run every requested app. Throws UnknownApplicationsException for names not in the catalogue. */
    List<ComputerRecommendation> recommendBySoftware(SoftwareRecommendationRequest request);

    /** Computers matching the hardware filters that are set. */
    List<ComputerSummary> recommendByHardware(HardwareSearchRequest request);
}
