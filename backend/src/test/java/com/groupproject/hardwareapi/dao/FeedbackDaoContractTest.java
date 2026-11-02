package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks every {@link FeedbackDao} method. Subclasses supply a fresh DAO and create users, so the in-memory and SQL
 * versions must behave the same. Uses sample computer C063 and app 111 (Microsoft Flight Simulator 2024).
 */
abstract class FeedbackDaoContractTest {

    protected abstract FeedbackDao dao();

    /** A new ordinary user; returns their user ID. */
    protected abstract long newUser();

    /** A new admin; returns their user ID. */
    protected abstract long newAdmin();

    private FeedbackRow send(Long userId, String subject) {
        return dao().create(new NewFeedback(userId, null, "suggestion", null, null, null, subject, "Details", null));
    }

    @Test
    void create_storesEveryField_andStartsAsNewAndNormal() {
        long sam = newUser();
        FeedbackRow row = dao().create(new NewFeedback(sam, null, "incorrect_result", "C063", 111, "Windows",
                "Verdict looks wrong", "It runs fine for me.", "http://localhost:5173/computer/C063"));
        assertThat(row.feedbackId()).isPositive();
        assertThat(row.userId()).isEqualTo(sam);
        assertThat(row.contactEmail()).isNull();
        assertThat(row.category()).isEqualTo("incorrect_result");
        assertThat(row.computerId()).isEqualTo("C063");
        assertThat(row.appId()).isEqualTo(111);
        assertThat(row.os()).isEqualTo("Windows");
        assertThat(row.subject()).isEqualTo("Verdict looks wrong");
        assertThat(row.message()).isEqualTo("It runs fine for me.");
        assertThat(row.pageUrl()).isEqualTo("http://localhost:5173/computer/C063");
        assertThat(row.status()).isEqualTo("new");
        assertThat(row.priority()).isEqualTo("normal");
        assertThat(row.assignedAdminId()).isNull();
        assertThat(row.createdAt()).isNotNull();
        assertThat(row.updatedAt()).isNotNull();
        assertThat(row.resolvedAt()).isNull();
        assertThat(dao().find(row.feedbackId())).contains(row);
    }

    @Test
    void create_withoutAUser_keepsTheContactEmail() {
        FeedbackRow row = dao().create(new NewFeedback(null, "visitor@example.org", "missing_computer", null, null,
                null, "Please add the Latitude 7490", "Common refurbished model.", null));
        assertThat(row.userId()).isNull();
        assertThat(row.contactEmail()).isEqualTo("visitor@example.org");
        assertThat(row.appId()).isNull();
    }

    @Test
    void find_unknownId_isEmpty() {
        assertThat(dao().find(999_999)).isEmpty();
    }

    @Test
    void findByUser_onlyTheirOwn_newestFirst() {
        long sam = newUser();
        long priya = newUser();
        FeedbackRow first = send(sam, "First");
        send(priya, "Priya's");
        send(null, "Anonymous");
        FeedbackRow second = send(sam, "Second");
        assertThat(dao().findByUser(sam)).extracting(FeedbackRow::feedbackId)
                .containsExactly(second.feedbackId(), first.feedbackId());
        assertThat(dao().findByUser(newUser())).isEmpty();
    }

    @Test
    void comments_oldestFirst_andInternalNotesOnlyWhenAsked() {
        long sam = newUser();
        long admin = newAdmin();
        FeedbackRow report = send(sam, "Report");
        FeedbackRow other = send(sam, "Other report");
        FeedbackCommentRow note = dao().addComment(report.feedbackId(), admin, "Internal note", true);
        FeedbackCommentRow reply = dao().addComment(report.feedbackId(), admin, "Thanks, looking into it", false);
        dao().addComment(other.feedbackId(), admin, "Elsewhere", false);

        assertThat(note.commentId()).isPositive();
        assertThat(note.feedbackId()).isEqualTo(report.feedbackId());
        assertThat(note.authorId()).isEqualTo(admin);
        assertThat(note.internal()).isTrue();
        assertThat(note.createdAt()).isNotNull();

        assertThat(dao().findComments(report.feedbackId(), true)).containsExactly(note, reply);
        assertThat(dao().findComments(report.feedbackId(), false)).containsExactly(reply);
        assertThat(dao().findComments(999_999, true)).isEmpty();
    }
}
