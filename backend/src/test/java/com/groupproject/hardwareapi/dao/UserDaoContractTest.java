package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;
import org.junit.jupiter.api.Test;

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
    void updatePasswordHash_changesOnlyTheHash() {
        UserAccount sam = dao().create("sam@example.com", "old-hash", "Sam");
        dao().updatePasswordHash(sam.userId(), "new-hash");
        UserAccount after = dao().findById(sam.userId()).orElseThrow();
        assertThat(after.passwordHash()).isEqualTo("new-hash");
        assertThat(after).usingRecursiveComparison().ignoringFields("passwordHash").isEqualTo(sam);
    }

    @Test
    void deactivate_closesTheAccount_butKeepsIt() {
        UserAccount sam = dao().create("sam@example.com", "h", "Sam");
        dao().deactivate(sam.userId());
        UserAccount after = dao().findByEmail("sam@example.com").orElseThrow();
        assertThat(after.active()).isFalse();
        assertThat(after.email()).isEqualTo("sam@example.com");
        // the email stays taken, so nobody can register as the closed account
        assertThatThrownBy(() -> dao().create("sam@example.com", "h", "New Sam"))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }
}
