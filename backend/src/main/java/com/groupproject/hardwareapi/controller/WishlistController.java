package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.AddWishlistItemRequest;
import com.groupproject.hardwareapi.dto.WishlistItem;
import com.groupproject.hardwareapi.dto.WishlistNoteRequest;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.service.WishlistService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * "My wishlist": PC parts the user likes and might buy later, each with an optional note. Needs a login; changes
 * need the CSRF token. Users only ever see and change their own items (the user comes from the session).
 */
@RestController
@RequestMapping("/api/me/wishlist")
public class WishlistController {

    private final WishlistService wishlist;
    private final CurrentUser currentUser;

    public WishlistController(WishlistService wishlist, CurrentUser currentUser) {
        this.wishlist = wishlist;
        this.currentUser = currentUser;
    }

    private long userId(AccountPrincipal me, HttpServletRequest request, HttpServletResponse response) {
        return currentUser.require(me, request, response).userId();
    }

    /**
     * Your wishlist, the most recently added first. Add ?build={id} (one of your saved builds) to see how each part
     * would fit it.
     */
    @GetMapping
    public List<WishlistItem> list(@AuthenticationPrincipal AccountPrincipal me,
                                   @RequestParam(name = "build", required = false) Long build,
                                   HttpServletRequest req, HttpServletResponse res) {
        return wishlist.items(userId(me, req, res), build);
    }

    /**
     * Adds a part: {"partId": "...", "note": "for the gaming build"} (the note is optional). 201 with the new item;
     * 200 with the existing one if the part is already on your wishlist; 400 for an unknown part or a full wishlist.
     */
    @PostMapping
    public ResponseEntity<WishlistItem> add(@AuthenticationPrincipal AccountPrincipal me,
                                            @Valid @RequestBody AddWishlistItemRequest body,
                                            HttpServletRequest req, HttpServletResponse res) {
        WishlistService.Added added = wishlist.add(userId(me, req, res), body);
        if (!added.created()) {
            return ResponseEntity.ok(added.item());
        }
        return ResponseEntity.created(URI.create("/api/me/wishlist/" + added.item().itemId())).body(added.item());
    }

    /** Changes an item's note: {"note": "..."}; a blank or missing note clears it. 404 for someone else's item. */
    @PatchMapping("/{id}")
    public WishlistItem updateNote(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                   @Valid @RequestBody WishlistNoteRequest body,
                                   HttpServletRequest req, HttpServletResponse res) {
        return wishlist.updateNote(userId(me, req, res), id, body.note());
    }

    /** Removes an item: 204, or 404. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                       HttpServletRequest req, HttpServletResponse res) {
        wishlist.remove(userId(me, req, res), id);
    }
}
