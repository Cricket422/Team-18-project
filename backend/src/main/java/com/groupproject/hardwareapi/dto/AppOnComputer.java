package com.groupproject.hardwareapi.dto;

/**
 * An app that runs on a given computer (Q2).
 *
 * @param os      the OS the verdict is for; Linux rows only appear when includeLinux=true
 * @param caveats e.g. "if Linux is installed"; may be null
 */
public record AppOnComputer(
        String appName,
        String category,
        String os,
        String verdict,
        String caveats) {
}
