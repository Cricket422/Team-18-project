package com.groupproject.hardwareapi.model;

import java.time.OffsetDateTime;

/** A part on a user's wishlist (app.wishlist_item), as stored. {@code note} is null when there isn't one. */
public record WishlistRow(long itemId, String partId, String note, OffsetDateTime addedAt) {
}
