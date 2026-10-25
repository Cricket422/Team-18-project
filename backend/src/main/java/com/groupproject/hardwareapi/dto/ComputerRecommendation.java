package com.groupproject.hardwareapi.dto;

/**
 * One result of a software-based recommendation (Q1): a computer that runs every requested app
 * on its own operating system.
 *
 * @param appsAtRecommended how many of the requested apps meet the vendor's recommended spec (the rest meet the minimum)
 */
public record ComputerRecommendation(
        String computerId,
        String brand,
        String model,
        int year,
        String formFactor,
        String os,
        int appsAtRecommended) {
}
