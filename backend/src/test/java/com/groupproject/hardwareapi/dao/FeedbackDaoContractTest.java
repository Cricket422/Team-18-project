package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackFilter;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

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
        assertThat(row.privacyCheckNeeded()).isFalse();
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

    // ------------------------------------------------------------------ the admin queue

    private static FeedbackFilter filter(Set<String> statuses, String priority, String category, Long assignee,
                                         boolean unassigned) {
        return new FeedbackFilter(statuses, priority, category, assignee, unassigned, false, 50, 0);
    }

    private static List<Long> ids(List<FeedbackRow> rows) {
        return rows.stream().map(FeedbackRow::feedbackId).toList();
    }

    @Test
    void search_mostUrgentFirst_thenOldest() {
        FeedbackRow a = send(null, "Report A");
        FeedbackRow b = send(null, "Report B");
        FeedbackRow c = send(null, "Report C");
        FeedbackRow d = send(null, "Report D");
        dao().updateStatusAndPriority(c.feedbackId(), "new", "high");
        dao().updateStatusAndPriority(a.feedbackId(), "new", "low");
        assertThat(ids(dao().search(filter(Set.of(), null, null, null, false))))
                .containsExactly(c.feedbackId(), b.feedbackId(), d.feedbackId(), a.feedbackId());
    }

    @Test
    void search_filters_andCountIgnoresPaging() {
        long admin = newAdmin();
        FeedbackRow open = send(null, "Open");
        FeedbackRow mine = dao().create(new NewFeedback(null, null, "website_bug", null, null, null, "Bug", "x", null));
        FeedbackRow done = send(null, "Done");
        dao().setAssignee(mine.feedbackId(), admin);
        dao().updateStatusAndPriority(mine.feedbackId(), "in_review", "high");
        dao().updateStatusAndPriority(done.feedbackId(), "resolved", "normal");

        assertThat(ids(dao().search(filter(FeedbackFilter.OPEN_STATUSES, null, null, null, false))))
                .containsExactly(mine.feedbackId(), open.feedbackId());
        assertThat(ids(dao().search(filter(Set.of("resolved"), null, null, null, false)))).containsExactly(done.feedbackId());
        assertThat(ids(dao().search(filter(Set.of(), "high", null, null, false)))).containsExactly(mine.feedbackId());
        assertThat(ids(dao().search(filter(Set.of(), null, "website_bug", null, false)))).containsExactly(mine.feedbackId());
        assertThat(ids(dao().search(filter(Set.of(), null, null, admin, false)))).containsExactly(mine.feedbackId());
        assertThat(ids(dao().search(filter(Set.of(), null, null, null, true))))
                .containsExactly(open.feedbackId(), done.feedbackId());

        FeedbackFilter page = new FeedbackFilter(Set.of(), null, null, null, false, false, 1, 1);
        assertThat(ids(dao().search(page))).containsExactly(open.feedbackId());   // second of three
        assertThat(dao().count(page)).isEqualTo(3);
        assertThat(dao().count(filter(Set.of("dismissed"), null, null, null, false))).isZero();
    }

    @Test
    void updateStatusAndPriority_setsAndClearsResolvedAt() {
        FeedbackRow row = send(null, "Report");
        FeedbackRow resolved = dao().updateStatusAndPriority(row.feedbackId(), "resolved", "high").orElseThrow();
        assertThat(resolved.status()).isEqualTo("resolved");
        assertThat(resolved.priority()).isEqualTo("high");
        assertThat(resolved.resolvedAt()).isNotNull();

        FeedbackRow dismissed = dao().updateStatusAndPriority(row.feedbackId(), "dismissed", "high").orElseThrow();
        assertThat(dismissed.resolvedAt()).isEqualTo(resolved.resolvedAt());     // still closed: time kept

        FeedbackRow reopened = dao().updateStatusAndPriority(row.feedbackId(), "in_review", "low").orElseThrow();
        assertThat(reopened.resolvedAt()).isNull();
        assertThat(dao().find(row.feedbackId())).contains(reopened);
        assertThat(dao().updateStatusAndPriority(999_999, "new", "normal")).isEmpty();
    }

    @Test
    void setAssignee_andBackToNobody() {
        long admin = newAdmin();
        FeedbackRow row = send(null, "Report");
        assertThat(dao().setAssignee(row.feedbackId(), admin).orElseThrow().assignedAdminId()).isEqualTo(admin);
        assertThat(dao().setAssignee(row.feedbackId(), null).orElseThrow().assignedAdminId()).isNull();
        assertThat(dao().setAssignee(999_999, admin)).isEmpty();
    }

    @Test
    void countComments_includesInternalNotes() {
        long admin = newAdmin();
        FeedbackRow row = send(null, "Report");
        assertThat(dao().countComments(row.feedbackId())).isZero();
        dao().addComment(row.feedbackId(), admin, "Note", true);
        dao().addComment(row.feedbackId(), admin, "Reply", false);
        assertThat(dao().countComments(row.feedbackId())).isEqualTo(2);
    }

    // ------------------------------------------------------------------ privacy checks and deleted accounts

    @Test
    void updateText_replacesSubjectAndMessage() {
        FeedbackRow row = send(newUser(), "From Sam Smith");
        FeedbackRow updated = dao().updateText(row.feedbackId(), "From [name removed]", "Details, tidied").orElseThrow();
        assertThat(updated.subject()).isEqualTo("From [name removed]");
        assertThat(updated.message()).isEqualTo("Details, tidied");
        assertThat(updated.userId()).isEqualTo(row.userId());
        assertThat(dao().find(row.feedbackId())).contains(updated);
        assertThat(dao().updateText(999_999, "abc", "x")).isEmpty();
    }

    @Test
    void setPrivacyCheckNeeded_andTheQueueFilter() {
        FeedbackRow first = send(newUser(), "First report");
        FeedbackRow second = send(newUser(), "Second report");
        assertThat(dao().setPrivacyCheckNeeded(second.feedbackId(), true).orElseThrow().privacyCheckNeeded()).isTrue();

        FeedbackFilter needsCheck = new FeedbackFilter(Set.of(), null, null, null, false, true, 50, 0);
        assertThat(ids(dao().search(needsCheck))).containsExactly(second.feedbackId());
        assertThat(dao().count(needsCheck)).isEqualTo(1);
        assertThat(ids(dao().search(filter(Set.of(), null, null, null, false))))
                .contains(first.feedbackId(), second.feedbackId());

        assertThat(dao().setPrivacyCheckNeeded(second.feedbackId(), false).orElseThrow().privacyCheckNeeded()).isFalse();
        assertThat(dao().count(needsCheck)).isZero();
        assertThat(dao().setPrivacyCheckNeeded(999_999, true)).isEmpty();
    }

    @Test
    void updateCommentBody_changesOnlyThatComment() {
        long admin = newAdmin();
        FeedbackRow report = send(newUser(), "A report");
        FeedbackCommentRow reply = dao().addComment(report.feedbackId(), admin, "Thanks Sam!", false);
        FeedbackCommentRow note = dao().addComment(report.feedbackId(), admin, "Sam emailed too", true);

        dao().updateCommentBody(reply.commentId(), "Thanks [name removed]!");

        assertThat(dao().findComments(report.feedbackId(), true))
                .extracting(FeedbackCommentRow::body)
                .containsExactly("Thanks [name removed]!", note.body());
    }

    @Test
    void findBySender_coversTheirAccountAndLoggedOutReportsWithTheirEmail() {
        long sam = newUser();
        FeedbackRow fromAccount = send(sam, "Sent while logged in");
        FeedbackRow loggedOut = dao().create(new NewFeedback(null, "Sam@Example.com", "other", null, null, null,
                "Sent while logged out", "Details", null));
        send(newUser(), "Someone else");
        dao().create(new NewFeedback(null, "visitor@example.org", "other", null, null, null, "Another visitor",
                "Details", null));

        assertThat(ids(dao().findBySender(sam, "sam@example.com")))
                .containsExactlyInAnyOrder(fromAccount.feedbackId(), loggedOut.feedbackId());
        assertThat(ids(dao().findBySender(sam, null))).containsExactly(fromAccount.feedbackId());
    }

    @Test
    void anonymise_keepsTheReport_withoutItsSender() {
        long sam = newUser();
        long admin = newAdmin();
        FeedbackRow row = send(sam, "From Sam");
        dao().setAssignee(row.feedbackId(), admin);
        dao().updateStatusAndPriority(row.feedbackId(), "in_review", "high");
        FeedbackRow loggedOut = dao().create(new NewFeedback(null, "sam@example.com", "other", null, null, null,
                "Logged out", "Details", null));

        FeedbackRow done = dao().anonymise(row.feedbackId(), "From [name removed]", "Details").orElseThrow();
        FeedbackRow doneToo = dao().anonymise(loggedOut.feedbackId(), "Logged out", "Details").orElseThrow();

        assertThat(done.userId()).isNull();
        assertThat(done.contactEmail()).isNull();
        assertThat(done.subject()).isEqualTo("From [name removed]");
        assertThat(done.privacyCheckNeeded()).isTrue();
        assertThat(done.status()).isEqualTo("in_review");          // the admin workflow carries on
        assertThat(done.priority()).isEqualTo("high");
        assertThat(done.assignedAdminId()).isEqualTo(admin);
        assertThat(doneToo.contactEmail()).isNull();
        assertThat(dao().findByUser(sam)).isEmpty();
        assertThat(dao().findBySender(sam, "sam@example.com")).isEmpty();
        assertThat(dao().anonymise(999_999, "abc", "x")).isEmpty();
    }

    @Test
    void unassignAdmin_returnsTheirReportsToTheQueue() {
        long leaving = newAdmin();
        long staying = newAdmin();
        FeedbackRow a = send(newUser(), "Report A");
        FeedbackRow b = send(newUser(), "Report B");
        FeedbackRow c = send(newUser(), "Report C");
        dao().setAssignee(a.feedbackId(), leaving);
        dao().setAssignee(b.feedbackId(), leaving);
        dao().setAssignee(c.feedbackId(), staying);

        assertThat(dao().unassignAdmin(leaving)).isEqualTo(2);

        assertThat(dao().find(a.feedbackId()).orElseThrow().assignedAdminId()).isNull();
        assertThat(dao().find(b.feedbackId()).orElseThrow().assignedAdminId()).isNull();
        assertThat(dao().find(c.feedbackId()).orElseThrow().assignedAdminId()).isEqualTo(staying);
    }
}
