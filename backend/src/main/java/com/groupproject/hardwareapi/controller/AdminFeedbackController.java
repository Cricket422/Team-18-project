package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.AdminCommentRequest;
import com.groupproject.hardwareapi.dto.AdminFeedbackDetail;
import com.groupproject.hardwareapi.dto.AdminFeedbackPage;
import com.groupproject.hardwareapi.dto.AssignFeedbackRequest;
import com.groupproject.hardwareapi.dto.EditCommentRequest;
import com.groupproject.hardwareapi.dto.UpdateFeedbackRequest;
import com.groupproject.hardwareapi.model.FeedbackFilter;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.service.AdminFeedbackService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The admin feedback queue. Everything here needs an admin login (SecurityConfig blocks everyone else, and
 * CurrentUser re-checks the role on each request); changes need the CSRF token.
 */
@RestController
@RequestMapping("/api/admin/feedback")
public class AdminFeedbackController {

    private final AdminFeedbackService feedback;
    private final CurrentUser currentUser;

    public AdminFeedbackController(AdminFeedbackService feedback, CurrentUser currentUser) {
        this.feedback = feedback;
        this.currentUser = currentUser;
    }

    /**
     * The queue, most urgent first (high priority, then oldest). Example:
     * GET /api/admin/feedback?status=open&assignee=me&limit=20.
     *
     * @param status   repeatable: new, in_review, resolved, dismissed, or "open" (new + in_review, the default) or "all"
     * @param assignee "me", "none" (nobody's handling it) or an admin's user ID
     * @param privacyCheck "needed": only reports from deleted accounts still waiting for an admin to check them for
     *                 personal details. With this, status defaults to "all" instead of "open"
     */
    @GetMapping
    public AdminFeedbackPage queue(
            @AuthenticationPrincipal AccountPrincipal me,
            @RequestParam(name = "status", required = false)
            List<@Pattern(regexp = "open|all|new|in_review|resolved|dismissed",
                          message = "status must be open, all, new, in_review, resolved or dismissed") String> status,
            @RequestParam(name = "priority", required = false)
            @Pattern(regexp = "low|normal|high", message = "priority must be low, normal or high") String priority,
            @RequestParam(name = "category", required = false)
            @Pattern(regexp = "incorrect_result|missing_software|missing_computer|data_error|website_bug|suggestion|other",
                     message = "category is not a feedback category") String category,
            @RequestParam(name = "assignee", required = false)
            @Pattern(regexp = "me|none|[0-9]{1,18}", message = "assignee must be me, none or a user ID") String assignee,
            @RequestParam(name = "privacyCheck", required = false)
            @Pattern(regexp = "needed", message = "privacyCheck must be needed") String privacyCheck,
            @RequestParam(name = "limit", defaultValue = "50")
            @Min(value = 1, message = "limit must be 1 to 100") @Max(value = 100, message = "limit must be 1 to 100")
            int limit,
            @RequestParam(name = "offset", defaultValue = "0") @Min(value = 0, message = "offset must be 0 or more")
            int offset,
            HttpServletRequest req, HttpServletResponse res) {
        long adminId = currentUser.requireAdmin(me, req, res).userId();
        boolean privacyCheckOnly = privacyCheck != null;
        if (status == null || status.isEmpty()) {
            status = List.of(privacyCheckOnly ? "all" : "open");
        }
        Set<String> statuses = new HashSet<>();
        for (String s : status) {
            switch (s) {
                case "open" -> statuses.addAll(FeedbackFilter.OPEN_STATUSES);
                case "all" -> statuses.addAll(FeedbackFilter.ALL_STATUSES);
                default -> statuses.add(s);
            }
        }
        Long assigneeId = assignee == null || assignee.equals("none") ? null
                : assignee.equals("me") ? adminId : Long.parseLong(assignee);
        return feedback.queue(new FeedbackFilter(statuses, priority, category, assigneeId, "none".equals(assignee),
                privacyCheckOnly, limit, offset));
    }

    /** One report with everything: the sender's contact details, the replies and the internal notes. */
    @GetMapping("/{id}")
    public AdminFeedbackDetail detail(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                      HttpServletRequest req, HttpServletResponse res) {
        currentUser.requireAdmin(me, req, res);
        return feedback.detail(id);
    }

    /**
     * Changes the status and/or priority, e.g. {"status": "resolved"}; or, for a report from a deleted account, the
     * subject and message with personal details blanked, and "privacyChecked": true once it's been checked.
     */
    @PatchMapping("/{id}")
    public AdminFeedbackDetail update(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                      @Valid @RequestBody UpdateFeedbackRequest body,
                                      HttpServletRequest req, HttpServletResponse res) {
        currentUser.requireAdmin(me, req, res);
        return feedback.update(id, body);
    }

    /** Gives the report to an admin, e.g. {"adminId": 1}. 400 if that account isn't an active admin. */
    @PutMapping("/{id}/assignee")
    public AdminFeedbackDetail assign(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                      @Valid @RequestBody AssignFeedbackRequest body,
                                      HttpServletRequest req, HttpServletResponse res) {
        currentUser.requireAdmin(me, req, res);
        return feedback.assign(id, body.adminId());
    }

    /** Leaves the report with nobody. */
    @DeleteMapping("/{id}/assignee")
    public AdminFeedbackDetail unassign(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                        HttpServletRequest req, HttpServletResponse res) {
        currentUser.requireAdmin(me, req, res);
        return feedback.unassign(id);
    }

    /**
     * Adds a reply the sender sees, or with "internal": true a note only admins see. 201 with the whole report.
     */
    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminFeedbackDetail comment(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                       @Valid @RequestBody AdminCommentRequest body,
                                       HttpServletRequest req, HttpServletResponse res) {
        long adminId = currentUser.requireAdmin(me, req, res).userId();
        return feedback.comment(id, adminId, body);
    }

    /**
     * Replaces the text of a reply or internal note, e.g. {"body": "Thanks [name removed], we've fixed it."}, to blank
     * personal details on a report from a deleted account. 404 if the report has no such comment.
     */
    @PatchMapping("/{id}/comments/{commentId}")
    public AdminFeedbackDetail editComment(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                           @PathVariable("commentId") long commentId,
                                           @Valid @RequestBody EditCommentRequest body,
                                           HttpServletRequest req, HttpServletResponse res) {
        currentUser.requireAdmin(me, req, res);
        return feedback.editComment(id, commentId, body.body());
    }
}
