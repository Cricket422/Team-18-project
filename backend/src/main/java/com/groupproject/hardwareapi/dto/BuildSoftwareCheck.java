package com.groupproject.hardwareapi.dto;

import java.util.List;
import java.util.Map;

/**
 * Response of POST /api/pc-builds/software: what a PC build can run.
 *
 * @param buildVerdict  the build check's verdict ("works", "check the notes" or "won't work"), so a page can warn
 *                      that the parts don't fit together before trusting the software answers
 * @param graphics      the graphics the GPU checks used: the card's name, the CPU's built-in graphics, or null
 * @param summary       how many apps got each verdict, best first
 * @param notes         notes about the whole check, e.g. storage being checked one app at a time
 * @param apps          one entry per app, by category then name
 */
public record BuildSoftwareCheck(String os, String buildVerdict, String graphics, Map<String, Integer> summary,
                                 List<String> notes, List<BuildAppCheck> apps) {
}
