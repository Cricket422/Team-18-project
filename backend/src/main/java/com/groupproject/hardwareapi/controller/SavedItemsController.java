package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.MyAppsCheck;
import com.groupproject.hardwareapi.dto.SaveAppRequest;
import com.groupproject.hardwareapi.dto.SaveComputerRequest;
import com.groupproject.hardwareapi.dto.SavedApp;
import com.groupproject.hardwareapi.dto.SavedComputer;
import com.groupproject.hardwareapi.dto.UpdateComputerRequest;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.service.SavedItemsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * "My computers" and "My software", and checking one against the other. Needs a login; changes need the CSRF
 * token. Users only ever see and change their own items (the user comes from the session, never the request).
 */
@RestController
@RequestMapping("/api/me")
public class SavedItemsController {

    private final SavedItemsService saved;
    private final CurrentUser currentUser;

    public SavedItemsController(SavedItemsService saved, CurrentUser currentUser) {
        this.saved = saved;
        this.currentUser = currentUser;
    }

    private long userId(AccountPrincipal me, HttpServletRequest request, HttpServletResponse response) {
        return currentUser.require(me, request, response).userId();
    }

    // ------------------------------------------------------------------ computers

    /** Your computers, the primary one first. */
    @GetMapping("/computers")
    public List<SavedComputer> computers(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                                         HttpServletResponse res) {
        return saved.computers(userId(me, req, res));
    }

    /**
     * Saves a computer you own. Example body: {"computerId": "C063", "nickname": "Study PC", "ramGb": 16}.
     * 201 with the saved computer; 200 with the one already saved if you'd saved that model before (it's left
     * unchanged, so sending the same request twice is safe); 400 for an unknown computer ID or too many computers.
     */
    @PostMapping("/computers")
    public ResponseEntity<SavedComputer> addComputer(@AuthenticationPrincipal AccountPrincipal me,
                                                     @Valid @RequestBody SaveComputerRequest body,
                                                     HttpServletRequest req, HttpServletResponse res) {
        SavedItemsService.Saved<SavedComputer> result = saved.addComputer(userId(me, req, res), body);
        SavedComputer computer = result.item();
        return result.created()
                ? ResponseEntity.created(URI.create("/api/me/computers/" + computer.userComputerId())).body(computer)
                : ResponseEntity.ok(computer);
    }

    /** One of your computers, or 404. */
    @GetMapping("/computers/{id}")
    public SavedComputer computer(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                  HttpServletRequest req, HttpServletResponse res) {
        return saved.computer(userId(me, req, res), id);
    }

    /** Replaces the nickname and upgrades. Example body: {"nickname": "Study PC", "ramGb": 32, "storageGb": null}. */
    @PutMapping("/computers/{id}")
    public SavedComputer updateComputer(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                        @Valid @RequestBody UpdateComputerRequest body,
                                        HttpServletRequest req, HttpServletResponse res) {
        return saved.updateComputer(userId(me, req, res), id, body);
    }

    /** Makes this your primary computer (the one GET /api/me/check uses). */
    @PostMapping("/computers/{id}/primary")
    public SavedComputer makePrimary(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                     HttpServletRequest req, HttpServletResponse res) {
        return saved.makePrimary(userId(me, req, res), id);
    }

    /** Removes a computer: 204. If it was primary, your oldest remaining computer becomes primary. */
    @DeleteMapping("/computers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeComputer(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                               HttpServletRequest req, HttpServletResponse res) {
        saved.removeComputer(userId(me, req, res), id);
    }

    // ------------------------------------------------------------------ apps

    /** Your apps, oldest first. */
    @GetMapping("/apps")
    public List<SavedApp> apps(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                               HttpServletResponse res) {
        return saved.apps(userId(me, req, res));
    }

    /**
     * Saves an app by its exact name. Example body: {"appName": "Blender"}.
     * 201 if newly saved, 200 if it already was; 400 for an unknown name.
     */
    @PostMapping("/apps")
    public ResponseEntity<SavedApp> addApp(@AuthenticationPrincipal AccountPrincipal me,
                                           @Valid @RequestBody SaveAppRequest body,
                                           HttpServletRequest req, HttpServletResponse res) {
        SavedItemsService.Saved<SavedApp> result = saved.addApp(userId(me, req, res), body.appName());
        return result.created()
                ? ResponseEntity.created(URI.create("/api/me/apps/" + result.item().appId())).body(result.item())
                : ResponseEntity.ok(result.item());
    }

    /** Removes an app (by its appId): 204, or 404 if you hadn't saved it. */
    @DeleteMapping("/apps/{appId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeApp(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("appId") int appId,
                          HttpServletRequest req, HttpServletResponse res) {
        saved.removeApp(userId(me, req, res), appId);
    }

    // ------------------------------------------------------------------ check

    /**
     * Checks all your saved apps against your primary computer, or the one given by ?computer={userComputerId}.
     * Your recorded RAM and storage upgrades are taken into account. 404 if you haven't saved a computer.
     */
    @GetMapping("/check")
    public MyAppsCheck check(@AuthenticationPrincipal AccountPrincipal me,
                             @RequestParam(name = "computer", required = false) Long computer,
                             HttpServletRequest req, HttpServletResponse res) {
        return saved.check(userId(me, req, res), computer);
    }
}
