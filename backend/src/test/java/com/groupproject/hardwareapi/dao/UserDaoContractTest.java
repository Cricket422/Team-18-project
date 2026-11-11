package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.model.UserFilter;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Checks every {@link UserDao} method. Subclasses supply a fresh, empty DAO for each test, so the in-memory and
 * SQL versions must behave the same.
 */
abstract class UserDaoContractTest {

    protected abstract UserDao dao();

    @Test
    void create_storesAnActiveOrdinaryAccount() {
        UserAccount sam = dao().create("sam@example.com", "$2a$10$hash", "Sam");
        assertThat(sam.userId()).isPositive();
        assertThat(sam.email()).isEqualTo("sam@example.com");
        assertThat(sam.passwordHash()).isEqualTo("$2a$10$hash");
        assertThat(sam.displayName()).isEqualTo("Sam");
        assertThat(sam.role()).isEqualTo("user");
        assertThat(sam.active()).isTrue();
        assertThat(sam.createdAt()).isNotNull();
        assertThat(sam.lastLoginAt()).isNull();
        assertThat(sam.mustChangePassword()).isFalse();
        assertThat(sam.sessionsValidFrom()).isNull();
    }

    @Test
    void create_givesEachAccountItsOwnId() {
        long first = dao().create("a@example.com", "h", "A").userId();
        long second = dao().create("b@example.com", "h", "B").userId();
        assertThat(second).isNotEqualTo(first);
    }

    @Test
    void create_rejectsAnEmailAlreadyUsed_ignoringCase() {
        dao().create("sam@example.com", "h", "Sam");
        assertThatThrownBy(() -> dao().create("SAM@Example.com", "h", "Another Sam"))
                .isInstanceOf(EmailAlreadyUsedException.class)
                .hasMessage("An account with the email SAM@Example.com already exists");
    }

    @Test
    void findByEmail_ignoresCase_andReturnsEveryField() {
        UserAccount created = dao().create("priya@example.com", "h", "Priya");
        UserAccount found = dao().findByEmail("Priya@EXAMPLE.com").orElseThrow();
        assertThat(found).isEqualTo(created);
        assertThat(dao().findByEmail("nobody@example.com")).isEmpty();
    }

    @Test
    void findById() {
        UserAccount created = dao().create("sam@example.com", "h", "Sam");
        assertThat(dao().findById(created.userId())).contains(created);
        assertThat(dao().findById(created.userId() + 1000)).isEmpty();
    }

    @Test
    void recordLogin_setsLastLoginTime() {
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        dao().recordLogin(sam.userId());
        UserAccount after = dao().findById(sam.userId()).orElseThrow();
        assertThat(after.lastLoginAt()).isNotNull().isAfterOrEqualTo(sam.createdAt());
        assertThat(after.email()).isEqualTo(sam.email());   // nothing else changes
    }

    @Test
    void updateDisplayName_changesOnlyTheName() {
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        dao().updateDisplayName(sam.userId(), "Samuel");
        UserAccount after = dao().findById(sam.userId()).orElseThrow();
        assertThat(after.displayName()).isEqualTo("Samuel");
        assertThat(after).usingRecursiveComparison().ignoringFields("displayName").isEqualTo(sam);
    }

    @Test
    void updatePasswordHash_changesTheHashAndFlags_only() {
        UserAccount sam = dao().create("sam@example.com", "old-hash", "Sam");
        OffsetDateTime now = now();
        dao().updatePasswordHash(sam.userId(), "temp-hash", true, now);
        UserAccount after = dao().findById(sam.userId()).orElseThrow();
        assertThat(after.passwordHash()).isEqualTo("temp-hash");
        assertThat(after.mustChangePassword()).isTrue();
        assertThat(after.sessionsValidFrom()).isAtSameInstantAs(now);
        assertThat(after).usingRecursiveComparison()
                .ignoringFields("passwordHash", "mustChangePassword", "sessionsValidFrom").isEqualTo(sam);

        dao().updatePasswordHash(sam.userId(), "new-hash", false, now);
        assertThat(dao().findById(sam.userId()).orElseThrow().mustChangePassword()).isFalse();
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    // ------------------------------------------------------------------ for admins

    private static UserFilter filter(String q, String role, Boolean active) {
        return new UserFilter(q, role, active, 50, 0);
    }

    private static List<String> emails(List<UserAccount> accounts) {
        return accounts.stream().map(UserAccount::email).toList();
    }

    @Test
    void search_byTextRoleAndStatus_oldestFirst() {
        UserAccount sam = dao().create("sam@example.com", "h", "Sam Smith");
        UserAccount priya = dao().create("priya@example.org", "h", "Priya");
        UserAccount boss = dao().create("boss@example.ac.uk", "h", "The Boss");
        dao().setRole(boss.userId(), "admin", null);
        dao().setActive(priya.userId(), false, now());

        assertThat(emails(dao().search(filter(null, null, null))))
                .containsExactly("sam@example.com", "priya@example.org", "boss@example.ac.uk");
        assertThat(emails(dao().search(filter("SMITH", null, null)))).containsExactly("sam@example.com");   // name
        assertThat(emails(dao().search(filter(".org", null, null)))).containsExactly("priya@example.org");  // email
        assertThat(emails(dao().search(filter(null, "admin", null)))).containsExactly("boss@example.ac.uk");
        assertThat(emails(dao().search(filter(null, null, false)))).containsExactly("priya@example.org");
        assertThat(emails(dao().search(filter(null, "user", true)))).containsExactly("sam@example.com");
        assertThat(dao().search(filter("%", null, null))).isEmpty();          // % is matched literally
        assertThat(dao().search(filter("_", null, null))).isEmpty();

        UserFilter page = new UserFilter(null, null, null, 1, 1);
        assertThat(emails(dao().search(page))).containsExactly("priya@example.org");
        assertThat(dao().count(page)).isEqualTo(3);
        assertThat(sam.userId()).isPositive();
    }

    @Test
    void countActiveAdmins_ignoresUsersAndInactiveAdmins() {
        UserAccount a = dao().create("a@example.com", "h", "A");
        UserAccount b = dao().create("b@example.com", "h", "B");
        dao().create("c@example.com", "h", "C");
        assertThat(dao().countActiveAdmins()).isZero();
        dao().setRole(a.userId(), "admin", null);
        dao().setRole(b.userId(), "admin", null);
        assertThat(dao().countActiveAdmins()).isEqualTo(2);
        dao().setActive(b.userId(), false, null);
        assertThat(dao().countActiveAdmins()).isEqualTo(1);
    }

    @Test
    void setActive_setRole_updateEmail_recordTheCutOff() {
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        OffsetDateTime t1 = now();
        dao().setActive(sam.userId(), false, t1);
        UserAccount after = dao().findById(sam.userId()).orElseThrow();
        assertThat(after.active()).isFalse();
        assertThat(after.sessionsValidFrom()).isAtSameInstantAs(t1);

        dao().setActive(sam.userId(), true, t1);
        dao().setRole(sam.userId(), "admin", t1.plusSeconds(1));
        after = dao().findById(sam.userId()).orElseThrow();
        assertThat(after.active()).isTrue();
        assertThat(after.role()).isEqualTo("admin");
        assertThat(after.sessionsValidFrom()).isAtSameInstantAs(t1.plusSeconds(1));

        dao().updateEmail(sam.userId(), "sam.smith@example.com", t1.plusSeconds(2));
        after = dao().findById(sam.userId()).orElseThrow();
        assertThat(after.email()).isEqualTo("sam.smith@example.com");
        assertThat(after.sessionsValidFrom()).isAtSameInstantAs(t1.plusSeconds(2));
        assertThat(dao().findByEmail("sam@example.com")).isEmpty();
    }

    @Test
    void updateEmail_toAnotherAccountsEmail_isRefused_ignoringCase() {
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        dao().create("priya@example.com", "h", "Priya");
        assertThatThrownBy(() -> dao().updateEmail(sam.userId(), "PRIYA@example.com", now()))
                .isInstanceOf(EmailAlreadyUsedException.class);
        assertThat(dao().findById(sam.userId()).orElseThrow().email()).isEqualTo("sam@example.com");
        dao().updateEmail(sam.userId(), "SAM@example.com", now());   // their own email in other case is fine
    }

    @Test
    void deactivate_closesTheAccount_butKeepsIt() {
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        assertThat(sam.selfDeactivated()).isFalse();
        OffsetDateTime at = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        dao().deactivate(sam.userId(), at);
        UserAccount after = dao().findByEmail("sam@example.com").orElseThrow();
        assertThat(after.active()).isFalse();
        assertThat(after.selfDeactivated()).isTrue();
        assertThat(after.sessionsValidFrom()).isEqualTo(at);      // every login ends
        assertThat(after.email()).isEqualTo("sam@example.com");
        // the email stays taken, so nobody can register as the closed account
        assertThatThrownBy(() -> dao().create("sam@example.com", "h", "New Sam"))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @Test
    void reactivateSelf_onlyForAnAccountTheUserDeactivated() {
        OffsetDateTime at = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        dao().deactivate(sam.userId(), at);

        assertThat(dao().reactivateSelf(sam.userId())).isTrue();
        UserAccount back = dao().findById(sam.userId()).orElseThrow();
        assertThat(back.active()).isTrue();
        assertThat(back.selfDeactivated()).isFalse();
        assertThat(back.sessionsValidFrom()).isEqualTo(at);       // logins from before deactivating stay ended
        assertThat(dao().reactivateSelf(sam.userId())).isFalse();  // already active

        UserAccount priya = dao().create("priya@example.com", "h", "Priya");
        assertThat(dao().reactivateSelf(priya.userId())).isFalse();
        dao().setActive(priya.userId(), false, at);                // suspended by an admin
        assertThat(dao().findById(priya.userId()).orElseThrow().selfDeactivated()).isFalse();
        assertThat(dao().reactivateSelf(priya.userId())).isFalse();
        assertThat(dao().findById(priya.userId()).orElseThrow().active()).isFalse();
        assertThat(dao().reactivateSelf(999_999)).isFalse();
    }

    @Test
    void anAdminSuspendingOrDeleting_aSelfDeactivatedAccount_stopsItReactivatingItself() {
        OffsetDateTime at = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        UserAccount priya = dao().create("priya@example.com", "h", "Priya");
        dao().deactivate(sam.userId(), at);
        dao().deactivate(priya.userId(), at);

        dao().setActive(sam.userId(), false, at);
        dao().erase(priya.userId(), at);

        assertThat(dao().reactivateSelf(sam.userId())).isFalse();
        assertThat(dao().reactivateSelf(priya.userId())).isFalse();
        assertThat(dao().findById(priya.userId()).orElseThrow().selfDeactivated()).isFalse();
    }

    @Test
    void erase_replacesThePersonalDetails_keepsTheRow_andFreesTheEmail() {
        UserAccount sam = dao().create("sam@example.com", "$2a$10$hash", "Sam Smith");
        dao().recordLogin(sam.userId());
        dao().setRole(sam.userId(), "admin", null);
        OffsetDateTime at = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);

        dao().erase(sam.userId(), at);

        UserAccount erased = dao().findById(sam.userId()).orElseThrow();
        assertThat(erased.email()).isEqualTo("deleted-" + sam.userId() + "@deleted.invalid");
        assertThat(erased.displayName()).isEqualTo("Deleted user");
        assertThat(erased.passwordHash()).isEqualTo(UserAccount.ERASED_PASSWORD_HASH);
        assertThat(erased.role()).isEqualTo("user");
        assertThat(erased.active()).isFalse();
        assertThat(erased.lastLoginAt()).isNull();
        assertThat(erased.mustChangePassword()).isFalse();
        assertThat(erased.sessionsValidFrom()).isEqualTo(at);
        assertThat(erased.erasedAt()).isEqualTo(at);
        assertThat(erased.isErased()).isTrue();
        assertThat(erased.createdAt()).isEqualTo(sam.createdAt());
        assertThat(dao().findByEmail("sam@example.com")).isEmpty();
        assertThat(dao().create("sam@example.com", "h", "New Sam").userId()).isNotEqualTo(sam.userId());
        assertThat(dao().countActiveAdmins()).isZero();
    }

    @Test
    void newAccounts_arentErased() {
        assertThat(dao().create("sam@example.com", "h", "Sam").erasedAt()).isNull();
    }
}
