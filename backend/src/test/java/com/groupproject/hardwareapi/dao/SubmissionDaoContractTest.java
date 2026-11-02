package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.DuplicateModelException;
import com.groupproject.hardwareapi.model.SubmissionRow;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks every {@link SubmissionDao} method, against both the in-memory and the SQL version. */
abstract class SubmissionDaoContractTest {

    protected abstract SubmissionDao dao();

    /** A new admin account; returns its user ID. */
    protected abstract long newAdmin();

    /** A catalogue computer ID that exists (for marking a submission imported). */
    protected String catalogueComputer() {
        return "C063";
    }

    private static final String ENTRY = "{\"model\": \"Latitude 7490\", \"year\": 2018}";

    @Test
    void create_storesADraft() {
        long admin = newAdmin();
        SubmissionRow row = dao().create("Latitude 7490", ENTRY, admin);
        assertThat(row.submissionId()).isPositive();
        assertThat(row.model()).isEqualTo("Latitude 7490");
        assertThat(row.entryJson()).contains("\"year\"").contains("2018");
        assertThat(row.status()).isEqualTo("draft");
        assertThat(row.createdBy()).isEqualTo(admin);
        assertThat(row.updatedBy()).isEqualTo(admin);
        assertThat(row.createdAt()).isNotNull();
        assertThat(row.approvedBy()).isNull();
        assertThat(row.computerId()).isNull();
        assertThat(dao().find(row.submissionId())).contains(row);
        assertThat(dao().find(999_999)).isEmpty();
    }

    @Test
    void modelNames_areUnique_ignoringCase() {
        long admin = newAdmin();
        SubmissionRow first = dao().create("Latitude 7490", ENTRY, admin);
        SubmissionRow other = dao().create("Latitude 5490", ENTRY, admin);
        assertThatThrownBy(() -> dao().create("LATITUDE 7490", ENTRY, admin)).isInstanceOf(DuplicateModelException.class);
        assertThatThrownBy(() -> dao().update(other.submissionId(), "latitude 7490", ENTRY, admin))
                .isInstanceOf(DuplicateModelException.class);
        assertThat(dao().update(first.submissionId(), "Latitude 7490", ENTRY, admin)).isPresent();   // its own name
    }

    @Test
    void workflow_draft_approved_editedBackToDraft_approved_imported() {
        long writer = newAdmin();
        long checker = newAdmin();
        long id = dao().create("Latitude 7490", ENTRY, writer).submissionId();

        SubmissionRow approved = dao().approve(id, checker).orElseThrow();
        assertThat(approved.status()).isEqualTo("approved");
        assertThat(approved.approvedBy()).isEqualTo(checker);
        assertThat(approved.approvedAt()).isNotNull();
        assertThat(dao().approve(id, checker)).isEmpty();                      // only drafts can be approved

        SubmissionRow edited = dao().update(id, "Latitude 7490 (16 GB)", "{\"model\": \"Latitude 7490 (16 GB)\"}", checker)
                .orElseThrow();
        assertThat(edited.status()).isEqualTo("draft");
        assertThat(edited.approvedBy()).isNull();
        assertThat(edited.model()).isEqualTo("Latitude 7490 (16 GB)");
        assertThat(edited.updatedBy()).isEqualTo(checker);
        assertThat(dao().markImported(id, catalogueComputer())).isEmpty();      // drafts can't be imported

        dao().approve(id, writer);
        SubmissionRow imported = dao().markImported(id, catalogueComputer()).orElseThrow();
        assertThat(imported.status()).isEqualTo("imported");
        assertThat(imported.computerId()).isEqualTo(catalogueComputer());
        assertThat(imported.importedAt()).isNotNull();
        assertThat(imported.approvedBy()).isEqualTo(writer);

        assertThat(dao().update(id, "x", ENTRY, writer)).isEmpty();             // imported: locked
        assertThat(dao().delete(id)).isFalse();
        assertThat(dao().find(id).orElseThrow().status()).isEqualTo("imported");
    }

    @Test
    void list_byStatus_mostRecentlyChangedFirst_andDelete() {
        long admin = newAdmin();
        long a = dao().create("Model A", ENTRY, admin).submissionId();
        long b = dao().create("Model B", ENTRY, admin).submissionId();
        long c = dao().create("Model C", ENTRY, admin).submissionId();
        dao().approve(b, admin);

        assertThat(dao().list(Set.of(), 50, 0)).extracting(SubmissionRow::submissionId).containsExactly(b, c, a);
        assertThat(dao().list(Set.of("draft"), 50, 0)).extracting(SubmissionRow::submissionId).containsExactly(c, a);
        assertThat(dao().list(Set.of(), 1, 1)).extracting(SubmissionRow::submissionId).containsExactly(c);
        assertThat(dao().count(Set.of())).isEqualTo(3);
        assertThat(dao().count(Set.of("approved"))).isEqualTo(1);

        assertThat(dao().delete(b)).isTrue();                                    // approved ones can be deleted
        assertThat(dao().delete(b)).isFalse();
        assertThat(dao().count(Set.of())).isEqualTo(2);
    }
}
