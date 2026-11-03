package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.HardwareEntry;
import com.groupproject.hardwareapi.dto.HardwareExport;
import com.groupproject.hardwareapi.dto.HardwareOptions;
import com.groupproject.hardwareapi.dto.SubmissionDetail;
import com.groupproject.hardwareapi.dto.SubmissionPage;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.service.AdminHardwareService;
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
 * Admins proposing new computers for the catalogue (see AdminHardwareService for the draft -> approved -> imported
 * workflow). Admins only; changes need the CSRF token.
 */
@RestController
@RequestMapping("/api/admin/hardware")
public class AdminHardwareController {

    private final AdminHardwareService hardware;
    private final CurrentUser currentUser;

    public AdminHardwareController(AdminHardwareService hardware, CurrentUser currentUser) {
        this.hardware = hardware;
        this.currentUser = currentUser;
    }

    private long adminId(AccountPrincipal me, HttpServletRequest req, HttpServletResponse res) {
        return currentUser.requireAdmin(me, req, res).userId();
    }

    /** Submissions, most recently changed first. {@code status}: draft, approved, imported or all (the default). */
    @GetMapping
    public SubmissionPage list(@AuthenticationPrincipal AccountPrincipal me,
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
        return hardware.list(status.equals("all") ? Set.of() : Set.of(status), limit, offset);
    }

    /** The allowed values for the coded fields (form factors, upgrade codes, Wi-Fi standards, ...). */
    @GetMapping("/options")
    public HardwareOptions options(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                                   HttpServletResponse res) {
        adminId(me, req, res);
        return hardware.options();
    }

    /**
     * Every approved entry that still passes every check, as the file the pipeline imports. Save it as
     * pipeline_source/computers/submissions/approved-YYYY-MM-DD.json (the browser suggests that name).
     */
    @GetMapping("/export")
    public ResponseEntity<HardwareExport> export(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                                                 HttpServletResponse res) {
        HardwareExport file = hardware.export(adminId(me, req, res));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"approved-" + LocalDate.now() + ".json\"")
                .body(file);
    }

    /** One submission with its entry and every issue stopping approval. */
    @GetMapping("/{id}")
    public SubmissionDetail get(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                HttpServletRequest req, HttpServletResponse res) {
        adminId(me, req, res);
        return hardware.get(id);
    }

    /** Saves a new draft (it may be incomplete; only model is required). 201 with its issues; 409 if the model is taken. */
    @PostMapping
    public ResponseEntity<SubmissionDetail> create(@AuthenticationPrincipal AccountPrincipal me,
                                                   @Valid @RequestBody HardwareEntry body,
                                                   HttpServletRequest req, HttpServletResponse res) {
        SubmissionDetail created = hardware.create(adminId(me, req, res), body);
        return ResponseEntity.created(URI.create("/api/admin/hardware/" + created.submissionId())).body(created);
    }

    /** Replaces the entry. An approved entry goes back to draft. 409 once it's imported. */
    @PutMapping("/{id}")
    public SubmissionDetail update(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                   @Valid @RequestBody HardwareEntry body,
                                   HttpServletRequest req, HttpServletResponse res) {
        return hardware.update(adminId(me, req, res), id, body);
    }

    /** Approves a draft with no issues. 422 with the issues otherwise; 409 once it's imported. */
    @PostMapping("/{id}/approve")
    public SubmissionDetail approve(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                    HttpServletRequest req, HttpServletResponse res) {
        return hardware.approve(adminId(me, req, res), id);
    }

    /** Deletes a draft or approved entry: 204. 409 once it's imported. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                       HttpServletRequest req, HttpServletResponse res) {
        hardware.delete(adminId(me, req, res), id);
    }
}
