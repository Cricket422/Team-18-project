package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.model.BuildEdit;
import com.groupproject.hardwareapi.model.BuildPartRef;

import java.util.ArrayList;
import java.util.List;

/** Works out what changed between two versions of a saved build, for its history. */
final class BuildEdits {

    private BuildEdits() {
    }

    /**
     * A rename, then the part changes slot by slot (in build order). Within a slot, a part that went out and one that
     * came in are a "replaced" (an upgrade); extra ones are "removed" or "added". Moving the same parts around
     * (e.g. swapping two RAM kits) isn't a change. Empty if nothing changed.
     */
    static List<BuildEdit> diff(String oldName, List<BuildPartRef> oldParts, String newName,
                                List<BuildPartRef> newParts) {
        List<BuildEdit> edits = new ArrayList<>();
        if (!oldName.equals(newName)) {
            edits.add(BuildEdit.renamed(oldName, newName));
        }
        for (String slot : PcPart.TYPES) {
            List<String> before = ids(oldParts, slot);
            List<String> after = ids(newParts, slot);
            List<String> out = minus(before, after);
            List<String> in = minus(after, before);
            for (int i = 0; i < Math.max(out.size(), in.size()); i++) {
                edits.add(BuildEdit.part(slot, i < out.size() ? out.get(i) : null, i < in.size() ? in.get(i) : null));
            }
        }
        return edits;
    }

    private static List<String> ids(List<BuildPartRef> parts, String slot) {
        return parts.stream().filter(p -> p.slot().equals(slot)).map(BuildPartRef::partId).toList();
    }

    /** {@code a} without one copy of each item in {@code b}, in order (so two identical RAM kits count twice). */
    private static List<String> minus(List<String> a, List<String> b) {
        List<String> left = new ArrayList<>(b);
        List<String> result = new ArrayList<>();
        for (String id : a) {
            if (!left.remove(id)) {
                result.add(id);
            }
        }
        return result;
    }
}
