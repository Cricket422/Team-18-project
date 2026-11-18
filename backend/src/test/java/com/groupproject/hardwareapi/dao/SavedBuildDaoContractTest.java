package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.BuildChangeRow;
import com.groupproject.hardwareapi.model.BuildEdit;
import com.groupproject.hardwareapi.model.BuildPartRef;
import com.groupproject.hardwareapi.model.SavedBuildRow;
import com.groupproject.hardwareapi.testing.RegressionTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks every {@link SavedBuildDao} method, so the in-memory and SQL versions behave the same. Uses parts from
 * sample-pc-parts.json (the SQL version needs them for its foreign keys).
 */
abstract class SavedBuildDaoContractTest {

    static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";
    static final String BOARD = "578fa78a-0ece-4592-ac81-d9bfbf4ace8e";
    static final String RAM = "ef29d4c6-3a70-42cc-9952-34d38eeed6ad";
    static final String RAM_2 = "000c0c27-8b0a-4760-92ec-89ef39e630d8";
    static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";
    static final String HDD = "6dd0af31-deb3-4af5-9f94-a234c4426f95";

    protected abstract SavedBuildDao dao();

    /** A new user with no saved builds; returns their user ID. */
    protected abstract long newUser();

    static BuildPartRef part(String slot, int position, String id) {
        return new BuildPartRef(slot, position, id);
    }

    @Test
    void addBuild_storesNameAndParts_inBuildOrder() {
        long sam = newUser();
        // given out of order: the stored build lists them by slot, then position
        SavedBuildRow row = dao().addBuild(sam, "Gaming PC", List.of(part("storage", 0, HDD), part("ram", 1, RAM_2),
                part("cpu", 0, CPU), part("ram", 0, RAM), part("gpu", 0, GPU), part("motherboard", 0, BOARD)));
        assertThat(row.buildId()).isPositive();
        assertThat(row.name()).isEqualTo("Gaming PC");
        assertThat(row.parts()).containsExactly(part("cpu", 0, CPU), part("motherboard", 0, BOARD),
                part("ram", 0, RAM), part("ram", 1, RAM_2), part("gpu", 0, GPU), part("storage", 0, HDD));
        assertThat(row.createdAt()).isNotNull();
        assertThat(row.updatedAt()).isNotNull();
        assertThat(dao().findBuild(sam, row.buildId())).contains(row);
    }

    @Test
    void findBuilds_newestFirst_onlyYourOwn() {
        long sam = newUser();
        long priya = newUser();
        long first = dao().addBuild(sam, "First", List.of(part("cpu", 0, CPU))).buildId();
        long second = dao().addBuild(sam, "Second", List.of(part("gpu", 0, GPU))).buildId();
        long hers = dao().addBuild(priya, "Hers", List.of(part("cpu", 0, CPU))).buildId();
        assertThat(dao().findBuilds(sam)).extracting(SavedBuildRow::buildId).containsExactly(second, first);
        assertThat(dao().findBuilds(sam).get(1).parts()).containsExactly(part("cpu", 0, CPU));
        assertThat(dao().findBuilds(priya)).extracting(SavedBuildRow::name).containsExactly("Hers");
        assertThat(dao().findBuild(sam, hers)).isEmpty();
        assertThat(dao().findBuilds(newUser())).isEmpty();
    }

    @Test
    void updateBuild_replacesNameAndEveryPart() {
        long sam = newUser();
        SavedBuildRow row = dao().addBuild(sam, "Old", List.of(part("cpu", 0, CPU), part("gpu", 0, GPU)));
        assertThat(dao().updateBuild(sam, row.buildId(), "New", List.of(part("motherboard", 0, BOARD)), List.of()))
                .isTrue();
        SavedBuildRow updated = dao().findBuild(sam, row.buildId()).orElseThrow();
        assertThat(updated.name()).isEqualTo("New");
        assertThat(updated.parts()).containsExactly(part("motherboard", 0, BOARD));
        assertThat(updated.createdAt()).isEqualTo(row.createdAt());
        assertThat(updated.updatedAt()).isAfterOrEqualTo(row.updatedAt());
    }

    @Test
    void updateAndRemove_someoneElsesBuild_doNothing() {
        long sam = newUser();
        long priya = newUser();
        long id = dao().addBuild(sam, "Sam's", List.of(part("cpu", 0, CPU))).buildId();
        assertThat(dao().updateBuild(priya, id, "Mine now", List.of(), List.of(BuildEdit.renamed("Sam's", "Mine now"))))
                .isFalse();
        assertThat(dao().findChanges(priya, id)).isEmpty();
        assertThat(dao().findChanges(sam, id)).hasSize(1);                      // only "created": nothing recorded
        assertThat(dao().removeBuild(priya, id)).isFalse();
        assertThat(dao().findBuild(sam, id).orElseThrow().name()).isEqualTo("Sam's");
        assertThat(dao().findBuild(sam, id).orElseThrow().parts()).hasSize(1);
    }

    @Test
    void removeBuild() {
        long sam = newUser();
        long id = dao().addBuild(sam, "Gone", List.of(part("cpu", 0, CPU))).buildId();
        assertThat(dao().removeBuild(sam, id)).isTrue();
        assertThat(dao().findBuild(sam, id)).isEmpty();
        assertThat(dao().removeBuild(sam, id)).isFalse();
    }

    // ------------------------------------------------------------------ history

    private static List<BuildEdit> edits(List<BuildChangeRow> rows) {
        return rows.stream().map(BuildChangeRow::edit).toList();
    }

    @Test
    void addBuild_recordsCreated() {
        long sam = newUser();
        long id = dao().addBuild(sam, "Gaming PC", List.of(part("cpu", 0, CPU))).buildId();
        List<BuildChangeRow> history = dao().findChanges(sam, id);
        assertThat(edits(history)).containsExactly(BuildEdit.created("Gaming PC"));
        assertThat(history.get(0).changedAt()).isNotNull();
    }

    // Bug fixed: the edits of one save could come back out of order in PostgreSQL.
    @RegressionTest
    @Test
    void updateBuild_recordsEveryEdit_newestSaveFirst() {
        long sam = newUser();
        long id = dao().addBuild(sam, "PC", List.of(part("cpu", 0, CPU), part("ram", 0, RAM))).buildId();
        dao().updateBuild(sam, id, "PC", List.of(part("cpu", 0, CPU), part("ram", 0, RAM_2), part("gpu", 0, GPU)),
                List.of(BuildEdit.part("ram", RAM, RAM_2), BuildEdit.part("gpu", null, GPU)));
        dao().updateBuild(sam, id, "Gaming PC", List.of(part("cpu", 0, CPU), part("ram", 0, RAM_2)),
                List.of(BuildEdit.renamed("PC", "Gaming PC"), BuildEdit.part("gpu", GPU, null)));
        assertThat(edits(dao().findChanges(sam, id))).containsExactly(
                BuildEdit.renamed("PC", "Gaming PC"), BuildEdit.part("gpu", GPU, null),   // the second save
                BuildEdit.part("ram", RAM, RAM_2), BuildEdit.part("gpu", null, GPU),      // the first save
                BuildEdit.created("PC"));
        assertThat(BuildEdit.part("ram", RAM, RAM_2).change()).isEqualTo("replaced");
    }

    @Test
    void history_isOnlyYourOwn_andGoesWithTheBuild() {
        long sam = newUser();
        long id = dao().addBuild(sam, "PC", List.of(part("cpu", 0, CPU))).buildId();
        assertThat(dao().findChanges(newUser(), id)).isEmpty();
        dao().removeBuild(sam, id);
        assertThat(dao().findChanges(sam, id)).isEmpty();
    }

    @Test
    void deleteAllForUser_removesOnlyThatUsersBuilds() {
        long sam = newUser();
        long priya = newUser();
        dao().addBuild(sam, "Gaming PC", List.of(part("cpu", 0, CPU)));
        dao().addBuild(sam, "Office PC", List.of(part("gpu", 0, GPU)));
        SavedBuildRow priyas = dao().addBuild(priya, "Priya's PC", List.of(part("cpu", 0, CPU)));

        assertThat(dao().deleteAllForUser(sam)).isEqualTo(2);

        assertThat(dao().findBuilds(sam)).isEmpty();
        assertThat(dao().findBuilds(priya)).containsExactly(priyas);
        assertThat(dao().findChanges(priya, priyas.buildId())).isNotEmpty();
        assertThat(dao().deleteAllForUser(sam)).isZero();
    }
}
