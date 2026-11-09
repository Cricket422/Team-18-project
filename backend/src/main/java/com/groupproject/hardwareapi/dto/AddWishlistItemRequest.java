package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/me/wishlist: a PC part's ID (from GET /api/pc-parts) and an optional note. A blank note counts as
 * no note.
 */
public record AddWishlistItemRequest(@NotBlank(message = "partId is required") String partId,
                                     @Size(max = 200, message = "must be at most 200 characters") String note) {

    public AddWishlistItemRequest {
        partId = partId == null ? null : partId.trim();
        note = WishlistNoteRequest.clean(note);
    }
}
