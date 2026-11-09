package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AddWishlistItemRequest;
import com.groupproject.hardwareapi.dto.WishlistItem;

import java.util.List;

/** "My wishlist": PC parts a user likes and might buy later. Every method acts only on the given user's items. */
public interface WishlistService {

    int MAX_ITEMS = 100;

    /** The result of adding a part: the item, and whether it's new (false if the part was already on the wishlist). */
    record Added(WishlistItem item, boolean created) { }

    /**
     * The user's items, most recently added first. With {@code buildId}, each item also says how it would fit that
     * saved build (404 if the user has no such build).
     */
    List<WishlistItem> items(long userId, Long buildId);

    /**
     * Adds a part. Already on the wishlist: the existing item, unchanged. 400 (field partId) for an unknown part or a
     * full wishlist.
     */
    Added add(long userId, AddWishlistItemRequest request);

    /** Replaces the note (null clears it). 404 if the user has no such item. */
    WishlistItem updateNote(long userId, long itemId, String note);

    /** 404 if the user has no such item. */
    void remove(long userId, long itemId);
}
