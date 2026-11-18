package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.AuditDao;
import com.groupproject.hardwareapi.dao.InMemoryAuditDao;
import com.groupproject.hardwareapi.dao.InMemoryFeedbackDao;
import com.groupproject.hardwareapi.dao.InMemorySavedBuildDao;
import com.groupproject.hardwareapi.dao.InMemorySavedItemsDao;
import com.groupproject.hardwareapi.dao.InMemoryUserDao;
import com.groupproject.hardwareapi.dao.InMemoryWishlistDao;
import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.BuildPartRef;
import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Deleting an account (UK GDPR erasure), on the in-memory DAOs: what's deleted, what's kept and blanked, and the
 * rules in AccountService about who can delete themselves.
 */
@UnitTest
class AccountErasureTest {

    private static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";
    private static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";
    private static final String PASSWORD = "a long enough password";

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);   // fast, for tests
    private InMemoryUserDao users;
    private InMemorySavedItemsDao saved;
    private InMemorySavedBuildDao builds;
    private InMemoryWishlistDao wishlist;
    private InMemoryFeedbackDao feedback;
    private InMemoryAuditDao audit;
    private AccountErasure erasure;
    private AccountService accounts;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserDao();
        saved = new InMemorySavedItemsDao();
        builds = new InMemorySavedBuildDao();
        wishlist = new InMemoryWishlistDao();
        feedback = new InMemoryFeedbackDao();
        audit = new InMemoryAuditDao();
        // no database here, so Transactions simply runs the work
        var noTransactions = new Transactions(new StaticListableBeanFactory().getBeanProvider(PlatformTransactionManager.class));
        erasure = new AccountErasure(users, saved, builds, wishlist, feedback, audit, noTransactions);
        accounts = new AccountServiceImpl(users, encoder, erasure);
    }

    private UserAccount sam() {
        return users.create("sam.smith@example.com", encoder.encode(PASSWORD), "Sam Smith");
    }

    @Test
    void deletesEverythingTheySaved_keepsOtherPeoples() {
        long sam = sam().userId();
        long priya = users.create("priya@example.com", "h", "Priya").userId();
        saved.addComputer(sam, "C063", "Sam's laptop", null, null, true);
        saved.addApp(sam, 53);
        builds.addBuild(sam, "Sam's PC", List.of(new BuildPartRef("cpu", 0, CPU)));
        wishlist.addItem(sam, GPU, "for Sam's birthday");
        saved.addApp(priya, 53);
        wishlist.addItem(priya, GPU, null);

        AccountErasure.Result result = erasure.erase(sam);

        assertThat(result).isEqualTo(new AccountErasure.Result(2, 1, 1, 0));
        assertThat(saved.findComputers(sam)).isEmpty();
        assertThat(saved.findApps(sam)).isEmpty();
        assertThat(builds.findBuilds(sam)).isEmpty();
        assertThat(wishlist.findItems(sam)).isEmpty();
        assertThat(saved.findApps(priya)).hasSize(1);
        assertThat(wishlist.findItems(priya)).hasSize(1);
    }

    @Test
    void replacesTheAccountsDetails_soItCantLogIn() {
        long sam = sam().userId();
        erasure.erase(sam);
        UserAccount erased = users.findById(sam).orElseThrow();
        assertThat(erased.isErased()).isTrue();
        assertThat(erased.active()).isFalse();
        assertThat(erased.email()).isEqualTo(UserAccount.erasedEmail(sam));
        assertThat(erased.displayName()).isEqualTo(UserAccount.ERASED_NAME);
        assertThat(encoder.matches(PASSWORD, erased.passwordHash())).isFalse();
        assertThat(erased.sessionsValidFrom()).isNotNull();
    }

    @Test
    void keepsTheirFeedback_butBlanksAndUnlinksIt_andFlagsItForAnAdmin() {
        long sam = sam().userId();
        long admin = users.create("admin@example.com", "h", "Admin").userId();
        FeedbackRow report = feedback.create(new NewFeedback(sam, null, "incorrect_result", "C063", null, null,
                "Wrong verdict - Sam Smith", "Email me at sam.smith@example.com or ring 07700 900123. Steam runs fine.",
                null));
        FeedbackRow loggedOut = feedback.create(new NewFeedback(null, "sam.smith@example.com", "other", null, null,
                null, "Hello", "From G4 0BA", null));
        FeedbackRow someoneElse = feedback.create(new NewFeedback(null, "visitor@example.org", "other", null, null,
                null, "Hi from Sam", "Unrelated", null));
        feedback.addComment(report.feedbackId(), admin, "Thanks Sam, fixed now.", false);
        FeedbackCommentRow note = feedback.addComment(report.feedbackId(), admin, "Checked the benchmark.", true);

        assertThat(erasure.erase(sam).feedbackAnonymised()).isEqualTo(2);

        FeedbackRow after = feedback.find(report.feedbackId()).orElseThrow();
        assertThat(after.userId()).isNull();
        assertThat(after.subject()).isEqualTo("Wrong verdict - [name removed]");
        assertThat(after.message()).isEqualTo("Email me at [email removed] or ring [phone removed]. Steam runs fine.");
        assertThat(after.privacyCheckNeeded()).isTrue();
        assertThat(after.computerId()).isEqualTo("C063");     // what it's about stays, so it's still useful
        FeedbackRow loggedOutAfter = feedback.find(loggedOut.feedbackId()).orElseThrow();
        assertThat(loggedOutAfter.contactEmail()).isNull();
        assertThat(loggedOutAfter.message()).isEqualTo("From [postcode removed]");
        assertThat(feedback.findComments(report.feedbackId(), true)).extracting(FeedbackCommentRow::body)
                .containsExactly("Thanks [name removed], fixed now.", note.body());
        assertThat(feedback.find(someoneElse.feedbackId())).contains(someoneElse);   // another person's: untouched
    }

    @Test
    void blanksAuditDetailsAboutThem() {
        long sam = sam().userId();
        long admin = users.create("admin@example.com", "h", "Admin").userId();
        audit.record(admin, "account_edit", sam, null, "email sam@example.com -> sam.smith@example.com");

        erasure.erase(sam);

        assertThat(audit.find(sam, null, null, 10, 0).get(0).details()).isEqualTo(AuditDao.ERASED_DETAILS);
    }

    @Test
    void aDeletedAdmin_losesTheRole_andTheirFeedbackGoesBackToTheQueue() {
        long leaving = sam().userId();
        users.setRole(leaving, UserAccount.ROLE_ADMIN, null);
        FeedbackRow report = feedback.create(new NewFeedback(null, null, "other", null, null, null, "Report", "x", null));
        feedback.setAssignee(report.feedbackId(), leaving);

        erasure.erase(leaving);

        assertThat(users.findById(leaving).orElseThrow().role()).isEqualTo(UserAccount.ROLE_USER);
        assertThat(feedback.find(report.feedbackId()).orElseThrow().assignedAdminId()).isNull();
    }

    @Test
    void erasingTwice_changesNothingMore_andUnknownAccounts_are404() {
        long sam = sam().userId();
        erasure.erase(sam);
        UserAccount once = users.findById(sam).orElseThrow();
        assertThat(erasure.erase(sam)).isEqualTo(new AccountErasure.Result(0, 0, 0, 0));
        assertThat(users.findById(sam)).contains(once);
        assertThatThrownBy(() -> erasure.erase(999)).isInstanceOf(NotFoundException.class);
    }

    // ------------------------------------------------------------------ AccountService.deleteAccount

    @Test
    void deleteAccount_needsTheRightPassword() {
        long sam = sam().userId();
        saved.addApp(sam, 53);
        assertThatThrownBy(() -> accounts.deleteAccount(sam, "not my password"))
                .isInstanceOf(InvalidFieldException.class);
        assertThat(users.findById(sam).orElseThrow().isErased()).isFalse();
        assertThat(saved.findApps(sam)).hasSize(1);

        accounts.deleteAccount(sam, PASSWORD);
        assertThat(users.findById(sam).orElseThrow().isErased()).isTrue();
    }

    @Test
    void deleteAccount_theLastAdminCant() {
        long onlyAdmin = sam().userId();
        users.setRole(onlyAdmin, UserAccount.ROLE_ADMIN, null);
        assertThatThrownBy(() -> accounts.deleteAccount(onlyAdmin, PASSWORD))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("last admin");

        long another = users.create("another@example.com", "h", "Another").userId();
        users.setRole(another, UserAccount.ROLE_ADMIN, null);
        accounts.deleteAccount(onlyAdmin, PASSWORD);   // fine once someone else is an admin
        assertThat(users.findById(onlyAdmin).orElseThrow().isErased()).isTrue();
    }

    @Test
    void closeAccount_onlyDeactivates_andKeepsEverything() {
        long sam = sam().userId();
        saved.addApp(sam, 53);
        accounts.closeAccount(sam, PASSWORD);
        UserAccount closed = users.findById(sam).orElseThrow();
        assertThat(closed.active()).isFalse();
        assertThat(closed.isErased()).isFalse();
        assertThat(closed.email()).isEqualTo("sam.smith@example.com");
        assertThat(saved.findApps(sam)).hasSize(1);
    }

    @Test
    void reactivateOnLogin_needsTheRightPassword_andOnlyWorksForSelfDeactivation() {
        long sam = sam().userId();
        assertThat(accounts.reactivateOnLogin("sam.smith@example.com", PASSWORD)).isFalse();   // already active
        accounts.closeAccount(sam, PASSWORD);
        assertThat(accounts.reactivateOnLogin("sam.smith@example.com", "not my password")).isFalse();
        assertThat(users.findById(sam).orElseThrow().active()).isFalse();
        assertThat(accounts.reactivateOnLogin("  SAM.SMITH@example.com ", PASSWORD)).isTrue();
        assertThat(users.findById(sam).orElseThrow().active()).isTrue();

        long priya = users.create("priya@example.com", encoder.encode(PASSWORD), "Priya").userId();
        users.setActive(priya, false, null);                                                // suspended
        assertThat(accounts.reactivateOnLogin("priya@example.com", PASSWORD)).isFalse();
        assertThat(accounts.reactivateOnLogin("nobody@example.com", PASSWORD)).isFalse();
        assertThat(accounts.reactivateOnLogin(null, null)).isFalse();
    }
}
