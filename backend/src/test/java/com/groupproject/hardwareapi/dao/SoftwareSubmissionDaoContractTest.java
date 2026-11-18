package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.model.SoftwareSubmissionRow;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks every {@link SoftwareSubmissionDao} method, against both the in-memory and the SQL version. */
abstract class SoftwareSubmissionDaoContractTest {

    protected abstract SoftwareSubmissionDao dao();

    /** A new admin account; returns its user ID. */
    protected abstract long newAdmin();

    private static final String ENTRY = "{\"kind\": \"new\", \"appName\": \"Krita\", \"category\": \"Creative\"}";

    @Test
    void create_storesADraft() {
        long admin = newAdmin();
        SoftwareSubmissionRow row = dao().create("new", "Krita", null, ENTRY, admin);
        assertThat(row.submissionId()).isPositive();
        assertThat(row.kind()).isEqualTo("new");
        assertThat(row.appName()).isEqualTo("Krita");
        assertThat(row.appId()).isNull();
        assertThat(row.entryJson()).contains("\"category\"").contains("Creative");
        assertThat(row.status()).isEqualTo("draft");
        assertThat(row.createdBy()).isEqualTo(admin);
        assertThat(row.updatedBy()).isEqualTo(admin);
        assertThat(row.createdAt()).isNotNull();
        assertThat(row.approvedBy()).isNull();
        assertThat(row.importedAt()).isNull();
        assertThat(dao().find(row.submissionId())).contains(row);
        assertThat(dao().find(999_999)).isEmpty();

        SoftwareSubmissionRow edit = dao().create("edit", "Blender", 53, ENTRY, admin);
        assertThat(edit.kind()).isEqualTo("edit");
        assertThat(edit.appId()).isEqualTo(53);
    }

    @Test
    void oneOpenSubmissionPerName_ignoringCase() {
        long admin = newAdmin();
        SoftwareSubmissionRow first = dao().create("new", "Krita", null, ENTRY, admin);
        SoftwareSubmissionRow other = dao().create("edit", "Blender", 53, ENTRY, admin);
        assertThatThrownBy(() -> dao().create("new", "KRITA", null, ENTRY, admin))
                .isInstanceOf(ConflictException.class).hasMessageContaining("KRITA");
        assertThatThrownBy(() -> dao().update(other.submissionId(), "new", "krita", null, ENTRY, admin))
                .isInstanceOf(ConflictException.class);
        assertThat(dao().update(first.submissionId(), "new", "Krita", null, ENTRY, admin)).isPresent();  // its own name

        // once imported, the name is free for the next change to that app
        dao().approve(other.submissionId(), admin);
        dao().markImported(other.submissionId(), 53);
        assertThat(dao().create("edit", "Blender", 53, ENTRY, admin).status()).isEqualTo("draft");
    }

    @Test
    void workflow_draft_approved_editedBackToDraft_approved_imported() {
        long writer = newAdmin();
        long checker = newAdmin();
        long id = dao().create("new", "Krita", null, ENTRY, writer).submissionId();

        SoftwareSubmissionRow approved = dao().approve(id, checker).orElseThrow();
        assertThat(approved.status()).isEqualTo("approved");
        assertThat(approved.approvedBy()).isEqualTo(checker);
        assertThat(approved.approvedAt()).isNotNull();
        assertThat(dao().approve(id, checker)).isEmpty();                       // only drafts can be approved

        SoftwareSubmissionRow edited = dao().update(id, "new", "Krita 5", null, "{\"appName\": \"Krita 5\"}", checker)
                .orElseThrow();
        assertThat(edited.status()).isEqualTo("draft");
        assertThat(edited.approvedBy()).isNull();
        assertThat(edited.appName()).isEqualTo("Krita 5");
        assertThat(edited.entryJson()).contains("Krita 5");
        assertThat(edited.updatedBy()).isEqualTo(checker);
        assertThat(dao().markImported(id, 53)).isEmpty();                       // drafts can't be imported

        dao().approve(id, writer);
        SoftwareSubmissionRow imported = dao().markImported(id, 53).orElseThrow();
        assertThat(imported.status()).isEqualTo("imported");
        assertThat(imported.appId()).isEqualTo(53);
        assertThat(imported.importedAt()).isNotNull();
        assertThat(imported.approvedBy()).isEqualTo(writer);

        assertThat(dao().update(id, "new", "x", null, ENTRY, writer)).isEmpty();  // imported: locked
        assertThat(dao().delete(id)).isFalse();
        assertThat(dao().find(id).orElseThrow().status()).isEqualTo("imported");
    }

    @Test
    void list_byStatus_mostRecentlyChangedFirst_andDelete() {
        long admin = newAdmin();
        long a = dao().create("new", "App A", null, ENTRY, admin).submissionId();
        long b = dao().create("new", "App B", null, ENTRY, admin).submissionId();
        long c = dao().create("new", "App C", null, ENTRY, admin).submissionId();
        dao().approve(b, admin);

        assertThat(dao().list(Set.of(), 50, 0)).extracting(SoftwareSubmissionRow::submissionId)
                .containsExactly(b, c, a);
        assertThat(dao().list(Set.of("draft"), 50, 0)).extracting(SoftwareSubmissionRow::submissionId)
                .containsExactly(c, a);
        assertThat(dao().list(Set.of(), 1, 1)).extracting(SoftwareSubmissionRow::submissionId).containsExactly(c);
        assertThat(dao().count(Set.of())).isEqualTo(3);
        assertThat(dao().count(Set.of("approved"))).isEqualTo(1);

        assertThat(dao().delete(b)).isTrue();                                     // approved ones can be deleted
        assertThat(dao().delete(b)).isFalse();
        assertThat(dao().count(Set.of())).isEqualTo(2);
    }
}
