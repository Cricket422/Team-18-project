package com.groupproject.hardwareapi.dto;

import java.time.OffsetDateTime;

/**
 * A part on the user's wishlist.
 *
 * @param part     the part itself, with its type's own fields (as GET /api/pc-parts/{id})
 * @param note     the user's note, or null
 * @param retired  true if a newer data release dropped the part (it's no longer sold new)
 * @param fit      how it fits the saved build named by ?build=, or null when no build was asked about
 */
public record WishlistItem(long itemId, PcPart part, String note, OffsetDateTime addedAt, boolean retired,
                           WishlistFit fit) {
}
