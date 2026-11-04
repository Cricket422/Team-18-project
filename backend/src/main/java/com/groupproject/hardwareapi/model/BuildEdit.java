package com.groupproject.hardwareapi.model;

/**
 * One change to a saved build, to record in app.saved_build_change.
 *
 * @param change  "created", "renamed", "added", "removed" or "replaced"
 * @param slot    the part type, for part changes; null for "created" and "renamed"
 */
public record BuildEdit(String change, String slot, String oldPartId, String newPartId, String oldName,
                        String newName) {

    public static BuildEdit created(String name) {
        return new BuildEdit("created", null, null, null, null, name);
    }

    public static BuildEdit renamed(String from, String to) {
        return new BuildEdit("renamed", null, null, null, from, to);
    }

    public static BuildEdit part(String slot, String oldPartId, String newPartId) {
        String change = oldPartId == null ? "added" : newPartId == null ? "removed" : "replaced";
        return new BuildEdit(change, slot, oldPartId, newPartId, null, null);
    }
}
