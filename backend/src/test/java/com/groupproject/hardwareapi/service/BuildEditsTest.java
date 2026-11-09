package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.model.BuildEdit;
import com.groupproject.hardwareapi.model.BuildPartRef;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Working out what changed between two versions of a saved build. */
@UnitTest
class BuildEditsTest {

    static BuildPartRef p(String slot, int position, String id) {
        return new BuildPartRef(slot, position, id);
    }

    @Test
    void nothingChanged() {
        List<BuildPartRef> parts = List.of(p("cpu", 0, "c1"), p("ram", 0, "r1"), p("ram", 1, "r2"));
        assertThat(BuildEdits.diff("PC", parts, "PC", parts)).isEmpty();
        // the same RAM kits the other way round aren't a change
        assertThat(BuildEdits.diff("PC", parts, "PC", List.of(p("cpu", 0, "c1"), p("ram", 0, "r2"), p("ram", 1, "r1"))))
                .isEmpty();
    }

    @Test
    void anUpgradeIsAReplace() {
        assertThat(BuildEdits.diff("PC", List.of(p("cpu", 0, "c1"), p("gpu", 0, "old")),
                "PC", List.of(p("cpu", 0, "c1"), p("gpu", 0, "new"))))
                .containsExactly(new BuildEdit("replaced", "gpu", "old", "new", null, null));
    }

    @Test
    void addedRemovedAndRenamed_inBuildOrder() {
        assertThat(BuildEdits.diff("PC", List.of(p("gpu", 0, "g1"), p("storage", 0, "s1")),
                "Gaming PC", List.of(p("cpu", 0, "c1"), p("storage", 0, "s1"), p("storage", 1, "s2"))))
                .containsExactly(BuildEdit.renamed("PC", "Gaming PC"), BuildEdit.part("cpu", null, "c1"),
                        BuildEdit.part("gpu", "g1", null), BuildEdit.part("storage", null, "s2"));
    }

    @Test
    void severalOfOneSlot_pairOutWithIn_andCountCopies() {
        // two identical kits become one kit of another: one replaced, one removed
        assertThat(BuildEdits.diff("PC", List.of(p("ram", 0, "r1"), p("ram", 1, "r1")), "PC", List.of(p("ram", 0, "r9"))))
                .containsExactly(BuildEdit.part("ram", "r1", "r9"), BuildEdit.part("ram", "r1", null));
        // adding a second copy of a kit already there is an "added"
        assertThat(BuildEdits.diff("PC", List.of(p("ram", 0, "r1")), "PC", List.of(p("ram", 0, "r1"), p("ram", 1, "r1"))))
                .containsExactly(BuildEdit.part("ram", null, "r1"));
    }
}
