package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.SavedAppRow;
import com.groupproject.hardwareapi.model.SavedComputerRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks every {@link SavedItemsDao} method. Subclasses supply a fresh DAO and create users, so the in-memory and
 * SQL versions must behave the same. Uses sample computers (C063, C048, C007) and apps (7 Word, 53 Blender).
 */
abstract class SavedItemsDaoContractTest {

    protected abstract SavedItemsDao dao();

    /** A new user with no saved items; returns their user ID. */
    protected abstract long newUser();

    private static List<String> ids(List<SavedComputerRow> rows) {
        return rows.stream().map(SavedComputerRow::computerId).toList();
    }

    // ------------------------------------------------------------------ computers

    @Test
    void addComputer_storesEveryField() {
        long sam = newUser();
        SavedComputerRow row = dao().addComputer(sam, "C063", "Study PC", new BigDecimal("16"), new BigDecimal("512"), true);
        assertThat(row.userComputerId()).isPositive();
        assertThat(row.computerId()).isEqualTo("C063");
        assertThat(row.nickname()).isEqualTo("Study PC");
        assertThat(row.ramGb()).isEqualByComparingTo("16");
        assertThat(row.storageGb()).isEqualByComparingTo("512");
        assertThat(row.primary()).isTrue();
        assertThat(row.addedAt()).isNotNull();
        assertThat(dao().findComputer(sam, row.userComputerId())).contains(row);
    }

    @Test
    void findComputers_primaryFirst_thenOldestFirst() {
        long sam = newUser();
        dao().addComputer(sam, "C048", null, null, null, false);
        dao().addComputer(sam, "C007", null, null, null, false);
        dao().addComputer(sam, "C063", null, null, null, true);
        assertThat(ids(dao().findComputers(sam))).containsExactly("C063", "C048", "C007");
    }

    @Test
    void addingAPrimaryComputer_replacesTheOldPrimary() {
        long sam = newUser();
        dao().addComputer(sam, "C048", null, null, null, true);
        dao().addComputer(sam, "C063", null, null, null, true);
        List<SavedComputerRow> rows = dao().findComputers(sam);
        assertThat(rows).filteredOn(SavedComputerRow::primary).extracting(SavedComputerRow::computerId).containsExactly("C063");
    }

    @Test
    void usersOnlySeeTheirOwnComputers() {
        long sam = newUser();
        long priya = newUser();
        SavedComputerRow samsPc = dao().addComputer(sam, "C063", null, null, null, true);
        dao().addComputer(priya, "C048", null, null, null, true);

        assertThat(ids(dao().findComputers(sam))).containsExactly("C063");
        assertThat(dao().findComputer(priya, samsPc.userComputerId())).isEmpty();
        assertThat(dao().updateComputer(priya, samsPc.userComputerId(), "mine now", null, null)).isFalse();
        assertThat(dao().makePrimary(priya, samsPc.userComputerId())).isFalse();
        assertThat(dao().removeComputer(priya, samsPc.userComputerId())).isFalse();
        assertThat(dao().findComputer(sam, samsPc.userComputerId())).contains(samsPc);   // untouched
    }

    @Test
    void updateComputer_replacesNicknameAndUpgrades() {
        long sam = newUser();
        SavedComputerRow pc = dao().addComputer(sam, "C063", "Old name", new BigDecimal("16"), null, true);
        assertThat(dao().updateComputer(sam, pc.userComputerId(), "New name", null, new BigDecimal("1000"))).isTrue();
        SavedComputerRow after = dao().findComputer(sam, pc.userComputerId()).orElseThrow();
        assertThat(after.nickname()).isEqualTo("New name");
        assertThat(after.ramGb()).isNull();
        assertThat(after.storageGb()).isEqualByComparingTo("1000");
        assertThat(after.primary()).isTrue();
        assertThat(dao().updateComputer(sam, 999_999, "x", null, null)).isFalse();
    }

    @Test
    void makePrimary_leavesExactlyOnePrimary() {
        long sam = newUser();
        dao().addComputer(sam, "C063", null, null, null, true);
        SavedComputerRow laptop = dao().addComputer(sam, "C048", null, null, null, false);
        assertThat(dao().makePrimary(sam, laptop.userComputerId())).isTrue();
        List<SavedComputerRow> rows = dao().findComputers(sam);
        assertThat(ids(rows)).containsExactly("C048", "C063");
        assertThat(rows).filteredOn(SavedComputerRow::primary).hasSize(1);
        assertThat(dao().makePrimary(sam, 999_999)).isFalse();
    }

    @Test
    void removingThePrimary_promotesTheOldestRemaining() {
        long sam = newUser();
        SavedComputerRow first = dao().addComputer(sam, "C048", null, null, null, false);
        dao().addComputer(sam, "C007", null, null, null, false);
        SavedComputerRow primary = dao().addComputer(sam, "C063", null, null, null, true);

        assertThat(dao().removeComputer(sam, primary.userComputerId())).isTrue();

        assertThat(dao().findComputer(sam, first.userComputerId()).orElseThrow().primary()).isTrue();
        assertThat(dao().findComputers(sam)).filteredOn(SavedComputerRow::primary).hasSize(1);
        assertThat(dao().removeComputer(sam, primary.userComputerId())).isFalse();   // already gone
    }

    @Test
    void removingTheLastComputer_leavesNone() {
        long sam = newUser();
        SavedComputerRow pc = dao().addComputer(sam, "C063", null, null, null, true);
        dao().removeComputer(sam, pc.userComputerId());
        assertThat(dao().findComputers(sam)).isEmpty();
    }

    // ------------------------------------------------------------------ apps

    @Test
    void apps_addListRemove() {
        long sam = newUser();
        assertThat(dao().addApp(sam, 53)).isTrue();
        assertThat(dao().addApp(sam, 7)).isTrue();
        assertThat(dao().addApp(sam, 53)).isFalse();   // already saved: no change
        assertThat(dao().findApps(sam)).extracting(SavedAppRow::appId).containsExactlyInAnyOrder(53, 7);
        assertThat(dao().findApps(sam)).allSatisfy(a -> assertThat(a.addedAt()).isNotNull());

        assertThat(dao().removeApp(sam, 53)).isTrue();
        assertThat(dao().removeApp(sam, 53)).isFalse();
        assertThat(dao().findApps(sam)).extracting(SavedAppRow::appId).containsExactly(7);
    }

    @Test
    void usersOnlySeeTheirOwnApps() {
        long sam = newUser();
        long priya = newUser();
        dao().addApp(sam, 53);
        assertThat(dao().findApps(priya)).isEmpty();
        assertThat(dao().removeApp(priya, 53)).isFalse();
        assertThat(dao().findApps(sam)).extracting(SavedAppRow::appId).containsExactly(53);
    }

    // ------------------------------------------------------------------ deleting an account

    @Test
    void deleteAllForUser_removesOnlyThatUsersComputersAndApps() {
        long sam = newUser();
        long priya = newUser();
        dao().addComputer(sam, "C063", null, null, null, true);
        dao().addComputer(sam, "C048", null, null, null, false);
        dao().addApp(sam, 53);
        dao().addComputer(priya, "C063", null, null, null, true);
        dao().addApp(priya, 53);

        assertThat(dao().deleteAllForUser(sam)).isEqualTo(3);

        assertThat(dao().findComputers(sam)).isEmpty();
        assertThat(dao().findApps(sam)).isEmpty();
        assertThat(dao().findComputers(priya)).hasSize(1);
        assertThat(dao().findApps(priya)).hasSize(1);
        assertThat(dao().deleteAllForUser(sam)).isZero();
    }
}
