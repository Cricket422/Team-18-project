package com.groupproject.hardwareapi.model;

/**
 * One part of a saved build (a row of app.saved_build_part).
 *
 * @param slot      the part's type: "cpu", "motherboard", "ram", "gpu", "psu", "case", "cooler" or "storage"
 * @param position  0, or 1, 2, ... for a second RAM kit or drive
 */
public record BuildPartRef(String slot, int position, String partId) {
}
