package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.WishlistRow;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks every {@link WishlistDao} method, so the in-memory and SQL versions behave the same. Uses parts from
 * sample-pc-parts.json (the SQL version needs them for its foreign key).
 */
abstract class WishlistDaoContractTest {

    static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";
    static final String HDD = "6dd0af31-deb3-4af5-9f94-a234c4426f95";
    static final String CASE = "0000caee-142c-48f6-99be-9c6f4dd18845";

    protected abstract WishlistDao dao();

    /** A new user with an empty wishlist; returns their user ID. */
    protected abstract long newUser();

    @Test
    void addItem_storesPartAndNote() {
        long sam = newUser();
        WishlistRow row = dao().addItem(sam, GPU, "wait for a sale");
        assertThat(row.itemId()).isPositive();
        assertThat(row.partId()).isEqualTo(GPU);
        assertThat(row.note()).isEqualTo("wait for a sale");
        assertThat(row.addedAt()).isNotNull();
        assertThat(dao().findItem(sam, row.itemId())).contains(row);
        assertThat(dao().addItem(sam, HDD, null).note()).isNull();
    }

    @Test
    void findItems_newestFirst_onlyYourOwn() {
        long sam = newUser();
        long priya = newUser();
        long first = dao().addItem(sam, GPU, null).itemId();
        long second = dao().addItem(sam, HDD, null).itemId();
        long third = dao().addItem(sam, CASE, null).itemId();
        long hers = dao().addItem(priya, GPU, "hers").itemId();
        assertThat(dao().findItems(sam)).extracting(WishlistRow::itemId).containsExactly(third, second, first);
        assertThat(dao().findItems(priya)).extracting(WishlistRow::note).containsExactly("hers");
        assertThat(dao().findItem(sam, hers)).isEmpty();
        assertThat(dao().findItems(newUser())).isEmpty();
    }

    @Test
    void findItemForPart_findsOnlyYourItemForThatPart() {
        long sam = newUser();
        long priya = newUser();
        WishlistRow row = dao().addItem(sam, GPU, null);
        assertThat(dao().findItemForPart(sam, GPU)).contains(row);
        assertThat(dao().findItemForPart(sam, GPU.toUpperCase())).contains(row);   // a UUID, whatever its case
        assertThat(dao().findItemForPart(sam, HDD)).isEmpty();
        assertThat(dao().findItemForPart(priya, GPU)).isEmpty();
    }

    @Test
    void updateNote_replacesOrClearsIt() {
        long sam = newUser();
        WishlistRow row = dao().addItem(sam, GPU, "old");
        assertThat(dao().updateNote(sam, row.itemId(), "new")).isTrue();
        assertThat(dao().findItem(sam, row.itemId()).orElseThrow().note()).isEqualTo("new");
        assertThat(dao().updateNote(sam, row.itemId(), null)).isTrue();
        WishlistRow cleared = dao().findItem(sam, row.itemId()).orElseThrow();
        assertThat(cleared.note()).isNull();
        assertThat(cleared.addedAt()).isEqualTo(row.addedAt());
    }

    @Test
    void removeItem_deletesIt() {
        long sam = newUser();
        WishlistRow row = dao().addItem(sam, GPU, null);
        assertThat(dao().removeItem(sam, row.itemId())).isTrue();
        assertThat(dao().findItems(sam)).isEmpty();
        assertThat(dao().removeItem(sam, row.itemId())).isFalse();
    }

    @Test
    void updateAndRemove_someoneElsesItem_doNothing() {
        long sam = newUser();
        long priya = newUser();
        WishlistRow row = dao().addItem(sam, GPU, "mine");
        assertThat(dao().updateNote(priya, row.itemId(), "taken")).isFalse();
        assertThat(dao().removeItem(priya, row.itemId())).isFalse();
        assertThat(dao().findItem(sam, row.itemId()).orElseThrow().note()).isEqualTo("mine");
    }

    @Test
    void deleteAllForUser_removesOnlyThatUsersItems() {
        long sam = newUser();
        long priya = newUser();
        dao().addItem(sam, GPU, null);
        dao().addItem(sam, HDD, "a note");
        WishlistRow priyas = dao().addItem(priya, GPU, null);

        assertThat(dao().deleteAllForUser(sam)).isEqualTo(2);

        assertThat(dao().findItems(sam)).isEmpty();
        assertThat(dao().findItems(priya)).containsExactly(priyas);
        assertThat(dao().deleteAllForUser(sam)).isZero();
    }
}
