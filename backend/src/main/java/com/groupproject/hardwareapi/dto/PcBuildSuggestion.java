package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * One suggested PC build.
 *
 * @param brand         the CPU maker this build was made for
 * @param parts         the parts, in build order, each with the reason it was chosen
 * @param check         the build check of these parts (always "works" or "check the notes", never "won't work")
 * @param software      what the build can run, for the apps asked about
 * @param shortfalls    apps that don't reach the target on this build, with why (e.g. "Can't tell" for a CPU rule
 *                      naming a family); empty when every app reaches it
 * @param notes         things to know about this build, e.g. that cooling capacity isn't in the data
 */
public record PcBuildSuggestion(String brand, List<SuggestedPart> parts, BuildCheckResult check,
                                BuildSoftwareCheck software, List<String> shortfalls, List<String> notes) {
}
