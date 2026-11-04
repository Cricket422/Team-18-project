package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import com.groupproject.hardwareapi.dto.PcBuildRecommendation;
import com.groupproject.hardwareapi.dto.PcBuildRecommendationRequest;
import com.groupproject.hardwareapi.dto.SoftwareRecommendationRequest;
import com.groupproject.hardwareapi.service.BuildRecommendationService;
import com.groupproject.hardwareapi.service.RecommendationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The ways the website asks for recommendations. Both are POST with a JSON body because the
 * criteria are lists. An empty array in the response means "nothing matched", not an error.
 */
@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final BuildRecommendationService buildRecommendationService;

    public RecommendationController(RecommendationService recommendationService,
                                    BuildRecommendationService buildRecommendationService) {
        this.recommendationService = recommendationService;
        this.buildRecommendationService = buildRecommendationService;
    }

    /** Computers that run every app the user picked (Q1). */
    @PostMapping("/by-software")
    public List<ComputerRecommendation> bySoftware(@Valid @RequestBody SoftwareRecommendationRequest request) {
        return recommendationService.recommendBySoftware(request);
    }

    /** Computers matching the hardware filters the user set (Q4). Send {} for no filters. */
    @PostMapping("/by-hardware")
    public List<ComputerSummary> byHardware(@Valid @RequestBody HardwareSearchRequest request) {
        return recommendationService.recommendByHardware(request);
    }

    /**
     * A PC to build for the apps the user picked, next to the pre-built computers from /by-software: one build per
     * CPU maker, made of the least powerful parts that are enough, each checked for fit and for the apps.
     */
    @PostMapping("/pc-build")
    public PcBuildRecommendation pcBuild(@Valid @RequestBody PcBuildRecommendationRequest request) {
        return buildRecommendationService.recommend(request);
    }
}
