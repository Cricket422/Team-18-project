package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.Size;

/** Body of PATCH /api/me/wishlist/{id}: the new note. A blank or missing note clears it. */
public record WishlistNoteRequest(@Size(max = 200, message = "must be at most 200 characters") String note) {

    public WishlistNoteRequest {
        note = clean(note);
    }

    /** Spaces around a note are dropped, and a blank note is no note. */
    static String clean(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }
}
