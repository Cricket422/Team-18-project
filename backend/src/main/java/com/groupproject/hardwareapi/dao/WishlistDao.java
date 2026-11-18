package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.WishlistRow;

import java.util.List;
import java.util.Optional;

/**
 * A user's wishlist of PC parts (app.wishlist_item). Like {@link SavedBuildDao}, every method takes the user's ID and
 * only touches that user's items: another user's item behaves as if it doesn't exist. {@link SqlWishlistDao} and
 * {@link InMemoryWishlistDao}, checked by WishlistDaoContractTest. The caller checks the part ID first (the database
 * refuses unknown ones too).
 */
public interface WishlistDao {

    /** The user's items, the most recently added first. */
    List<WishlistRow> findItems(long userId);

    Optional<WishlistRow> findItem(long userId, long itemId);

    /** The user's item for this part, if they've already added it (each part is on a wishlist at most once). */
    Optional<WishlistRow> findItemForPart(long userId, String partId);

    /** Adds a part, with an optional note (null for none). The caller checks it isn't on the wishlist already. */
    WishlistRow addItem(long userId, String partId, String note);

    /** Replaces the note (null clears it). False if the user has no such item. */
    boolean updateNote(long userId, long itemId, String note);

    /** False if the user has no such item. */
    boolean removeItem(long userId, long itemId);

    /** Deletes a user's whole wishlist (when their account is deleted). How many items went. */
    int deleteAllForUser(long userId);
}
