package com.groupproject.hardwareapi.dto;

/**
 * One part of a suggested build.
 *
 * @param slot  "cpu", "motherboard", "ram", "gpu", "psu", "case", "cooler" or "storage"
 * @param why   why this part, e.g. "the lowest-scoring AMD CPU with a CPU Mark of at least 17000"
 */
public record SuggestedPart(String slot, PcPart part, String why) {
}
