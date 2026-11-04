package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.BuildChange;
import com.groupproject.hardwareapi.dto.BuildSoftwareCheck;
import com.groupproject.hardwareapi.dto.BuildUpgradeAdvice;
import com.groupproject.hardwareapi.dto.SaveBuildRequest;
import com.groupproject.hardwareapi.dto.SavedBuild;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.service.SavedBuildService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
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
 * "My PC builds": builds saved from the PC builder or a suggestion. Needs a login; changes need the CSRF token.
 * Users only ever see and change their own builds (the user comes from the session, never the request).
 */
@RestController
@RequestMapping("/api/me/builds")
public class SavedBuildController {

    private final SavedBuildService builds;
    private final CurrentUser currentUser;

    public SavedBuildController(SavedBuildService builds, CurrentUser currentUser) {
        this.builds = builds;
        this.currentUser = currentUser;
    }

    private long userId(AccountPrincipal me, HttpServletRequest request, HttpServletResponse response) {
        return currentUser.require(me, request, response).userId();
    }

    /** Your builds, newest first, each checked with the current rules. */
    @GetMapping
    public List<SavedBuild> list(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                                 HttpServletResponse res) {
        return builds.builds(userId(me, req, res));
    }

    /**
     * Saves a build. Example body: {"name": "Gaming PC", "cpu": "...", "motherboard": "...", "ram": ["..."]}.
     * 201 with the saved build; 400 for a bad part ID, no parts, or too many builds.
     */
    @PostMapping
    public ResponseEntity<SavedBuild> add(@AuthenticationPrincipal AccountPrincipal me,
                                          @Valid @RequestBody SaveBuildRequest body,
                                          HttpServletRequest req, HttpServletResponse res) {
        SavedBuild created = builds.add(userId(me, req, res), body);
        return ResponseEntity.created(URI.create("/api/me/builds/" + created.buildId())).body(created);
    }

    /** One of your builds, or 404. */
    @GetMapping("/{id}")
    public SavedBuild get(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                          HttpServletRequest req, HttpServletResponse res) {
        return builds.build(userId(me, req, res), id);
    }

    /**
     * What changed in the build and when, newest first: created, renamed, and parts added, removed or replaced
     * (an upgrade shows as "replaced", with the old and new part). 404 for someone else's build.
     */
    @GetMapping("/{id}/history")
    public List<BuildChange> history(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                     HttpServletRequest req, HttpServletResponse res) {
        return builds.history(userId(me, req, res), id);
    }

    /** Replaces the name and every part (same body as POST), recording what changed in the build's history. */
    @PutMapping("/{id}")
    public SavedBuild update(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                             @Valid @RequestBody SaveBuildRequest body, HttpServletRequest req,
                             HttpServletResponse res) {
        return builds.update(userId(me, req, res), id, body);
    }

    /** Deletes a build: 204, or 404. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                       HttpServletRequest req, HttpServletResponse res) {
        builds.remove(userId(me, req, res), id);
    }

    /**
     * What to upgrade in this build to run one app, as POST /api/pc-builds/upgrades.
     * Example: GET /api/me/builds/3/upgrades?app=Cyberpunk%202077&amp;target=recommended
     */
    @GetMapping("/{id}/upgrades")
    public BuildUpgradeAdvice upgrades(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                       @RequestParam(name = "app") @NotBlank(message = "app must not be blank") String app,
                                       @RequestParam(name = "target", defaultValue = "minimum")
                                       @Pattern(regexp = "minimum|recommended", message = "target must be minimum or recommended")
                                       String target,
                                       @RequestParam(name = "os", defaultValue = "Windows")
                                       @Pattern(regexp = "Windows|Linux", message = "os must be Windows or Linux") String os,
                                       @RequestParam(name = "limit", defaultValue = "3")
                                       @Min(value = 1, message = "limit must be at least 1")
                                       @Max(value = 10, message = "limit must be at most 10") int limit,
                                       HttpServletRequest req, HttpServletResponse res) {
        return builds.upgrades(userId(me, req, res), id, app, os, target, limit);
    }

    /**
     * What this build can run: your saved apps (every app if you haven't saved any), as POST /api/pc-builds/software.
     * Example: GET /api/me/builds/3/software?os=Linux. 400 if the build has no CPU.
     */
    @GetMapping("/{id}/software")
    public BuildSoftwareCheck software(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                       @RequestParam(name = "os", defaultValue = "Windows")
                                       @Pattern(regexp = "Windows|Linux", message = "os must be Windows or Linux") String os,
                                       HttpServletRequest req, HttpServletResponse res) {
        return builds.software(userId(me, req, res), id, os);
    }
}
