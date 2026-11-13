package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.SoftwareEntry;
import com.groupproject.hardwareapi.dto.SoftwareExport;
import com.groupproject.hardwareapi.dto.SoftwareOptions;
import com.groupproject.hardwareapi.dto.SoftwareSubmissionDetail;
import com.groupproject.hardwareapi.dto.SoftwareSubmissionPage;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.service.AdminSoftwareService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpHeaders;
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
import java.time.LocalDate;
import java.util.Set;

/**
 * Admins proposing new software for the catalogue, or changes to an app already in it (see AdminSoftwareService for
 * the draft -> approved -> imported workflow). Admins only; changes need the CSRF token.
 */
@RestController
@RequestMapping("/api/admin/software")
public class AdminSoftwareController {

    private final AdminSoftwareService software;
    private final CurrentUser currentUser;

    public AdminSoftwareController(AdminSoftwareService software, CurrentUser currentUser) {
        this.software = software;
        this.currentUser = currentUser;
    }

    private long adminId(AccountPrincipal me, HttpServletRequest req, HttpServletResponse res) {
        return currentUser.requireAdmin(me, req, res).userId();
    }

    /** Submissions, most recently changed first. {@code status}: draft, approved, imported or all (the default). */
    @GetMapping
    public SoftwareSubmissionPage list(@AuthenticationPrincipal AccountPrincipal me,
                                       @RequestParam(name = "status", defaultValue = "all")
                                       @Pattern(regexp = "draft|approved|imported|all",
                                                message = "status must be draft, approved, imported or all") String status,
                                       @RequestParam(name = "limit", defaultValue = "50")
                                       @Min(value = 1, message = "limit must be 1 to 100")
                                       @Max(value = 100, message = "limit must be 1 to 100") int limit,
                                       @RequestParam(name = "offset", defaultValue = "0")
                                       @Min(value = 0, message = "offset must be 0 or more") int offset,
                                       HttpServletRequest req, HttpServletResponse res) {
        adminId(me, req, res);
        return software.list(status.equals("all") ? Set.of() : Set.of(status), limit, offset);
    }

    /** The allowed values for the coded fields (categories, app types, availability, ...). */
    @GetMapping("/options")
    public SoftwareOptions options(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                                   HttpServletResponse res) {
        adminId(me, req, res);
        return software.options();
    }

    /** An edit entry for this app, filled in from the catalogue: change what's needed and POST it. 404 if no such app. */
    @GetMapping("/current/{appId}")
    public SoftwareEntry current(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("appId") int appId,
                                 HttpServletRequest req, HttpServletResponse res) {
        adminId(me, req, res);
        return software.current(appId);
    }

    /**
     * Every approved entry that still passes every check, as the file the pipeline imports. Save it as
     * pipeline_source/software/submissions/software-YYYY-MM-DD.json (the browser suggests that name).
     */
    @GetMapping("/export")
    public ResponseEntity<SoftwareExport> export(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                                                 HttpServletResponse res) {
        SoftwareExport file = software.export(adminId(me, req, res));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"software-" + LocalDate.now() + ".json\"")
                .body(file);
    }

    /** One submission with its entry, every issue stopping approval, and the rows the pipeline will write. */
    @GetMapping("/{id}")
    public SoftwareSubmissionDetail get(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                        HttpServletRequest req, HttpServletResponse res) {
        adminId(me, req, res);
        return software.get(id);
    }

    /**
     * Saves a new draft (it may be incomplete; only kind and appName are required). 201 with its issues; 409 if the
     * app already has an open submission.
     */
    @PostMapping
    public ResponseEntity<SoftwareSubmissionDetail> create(@AuthenticationPrincipal AccountPrincipal me,
                                                           @Valid @RequestBody SoftwareEntry body,
                                                           HttpServletRequest req, HttpServletResponse res) {
        SoftwareSubmissionDetail created = software.create(adminId(me, req, res), body);
        return ResponseEntity.created(URI.create("/api/admin/software/" + created.submissionId())).body(created);
    }

    /** Replaces the entry. An approved entry goes back to draft. 409 once it's imported. */
    @PutMapping("/{id}")
    public SoftwareSubmissionDetail update(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                           @Valid @RequestBody SoftwareEntry body,
                                           HttpServletRequest req, HttpServletResponse res) {
        return software.update(adminId(me, req, res), id, body);
    }

    /** Approves a draft with no issues. 422 with the issues otherwise; 409 once it's imported. */
    @PostMapping("/{id}/approve")
    public SoftwareSubmissionDetail approve(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                            HttpServletRequest req, HttpServletResponse res) {
        return software.approve(adminId(me, req, res), id);
    }

    /** Deletes a draft or approved entry: 204. 409 once it's imported. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                       HttpServletRequest req, HttpServletResponse res) {
        software.delete(adminId(me, req, res), id);
    }
}
