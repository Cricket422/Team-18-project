package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.ComputerParts;
import com.groupproject.hardwareapi.model.PartRequirement;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Read-only access to stand-alone CPUs/GPUs and the part-level app requirements.
 * Same pattern as {@link CatalogueDao}: {@link SqlComponentDao} (PostgreSQL) and {@link InMemoryComponentDao}
 * (sample data, "in-memory" profile), checked against each other by ComponentDaoContractTest.
 */
public interface ComponentDao {

    /**
     * Active parts whose name, match key or aliases contain every word. Best matches first: exact name match,
     * then shorter names, then higher scores.
     *
     * @param type  "cpu", "gpu", or null for both
     * @param words lower-case search words (at least one)
     */
    List<ComponentSummary> searchComponents(String type, List<String> words, int limit);

    /**
     * Every active part, for a pick-from-a-list menu: CPUs before GPUs, then by brand, then by name
     * (plain character order, so both implementations sort the same way).
     *
     * @param type "cpu", "gpu", or null for both
     */
    List<ComponentSummary> listComponents(String type);

    /** One part by ID, including retired ones (someone may have saved it). */
    Optional<ComponentSummary> findComponent(String componentId);

    /**
     * Part-level requirements of active apps on one OS, sorted by category then name.
     *
     * @param appNames exact app names, or empty for every app
     */
    List<PartRequirement> findPartRequirements(String os, List<String> appNames);

    /** A computer's CPU, GPU and upgrade notes. Empty if the computer doesn't exist. */
    Optional<ComputerParts> findComputerParts(String computerId);

    /**
     * Active parts that could replace a failing one: of {@code type}, in one of {@code segments}, with a score of at
     * least {@code minScore} (and at least {@code minVramGb} of VRAM when set), optionally from one {@code brand}.
     * Ordered from the least powerful part that's enough upwards, so suggestions don't overshoot.
     */
    List<ComponentSummary> findUpgradeCandidates(String type, List<String> segments, int minScore,
                                                 BigDecimal minVramGb, String brand);
}
