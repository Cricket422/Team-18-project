package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.AdminEditUserRequest;
import com.groupproject.hardwareapi.dto.AdminUserDetail;
import com.groupproject.hardwareapi.dto.AdminUserPage;
import com.groupproject.hardwareapi.dto.AuditPage;
import com.groupproject.hardwareapi.dto.PasswordResetResponse;
import com.groupproject.hardwareapi.dto.RoleChangeRequest;
import com.groupproject.hardwareapi.dto.SuspendRequest;
import com.groupproject.hardwareapi.model.UserFilter;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.service.AdminUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admins managing accounts, and the audit log of what admins have done. Admins only; changes need the CSRF
 * token. The rules (not yourself, other admins can only be demoted, never the last admin) are in AdminUserService;
 * breaking one gives 409.
 */
@RestController
public class AdminUserController {

    private final AdminUserService admin;
    private final CurrentUser currentUser;

    public AdminUserController(AdminUserService admin, CurrentUser currentUser) {
        this.admin = admin;
        this.currentUser = currentUser;
    }

    private long adminId(AccountPrincipal me, HttpServletRequest req, HttpServletResponse res) {
        return currentUser.requireAdmin(me, req, res).userId();
    }

    /**
     * Accounts, oldest first. Example: GET /api/admin/users?q=sam&role=user&status=active.
     *
     * @param q      part of an email address or display name
     * @param status active, inactive (closed or suspended) or all (the default)
     */
    @GetMapping("/api/admin/users")
    public AdminUserPage users(
            @AuthenticationPrincipal AccountPrincipal me,
            @RequestParam(name = "q", required = false) @Size(max = 100, message = "q must be at most 100 characters")
            String q,
            @RequestParam(name = "role", required = false)
            @Pattern(regexp = "user|admin", message = "role must be user or admin") String role,
            @RequestParam(name = "status", defaultValue = "all")
            @Pattern(regexp = "active|inactive|all", message = "status must be active, inactive or all") String status,
            @RequestParam(name = "limit", defaultValue = "50")
            @Min(value = 1, message = "limit must be 1 to 100") @Max(value = 100, message = "limit must be 1 to 100")
            int limit,
            @RequestParam(name = "offset", defaultValue = "0") @Min(value = 0, message = "offset must be 0 or more")
            int offset,
            HttpServletRequest req, HttpServletResponse res) {
        adminId(me, req, res);
        Boolean active = switch (status) {
            case "active" -> true;
            case "inactive" -> false;
            default -> null;
        };
        return admin.users(new UserFilter(q, role, active, limit, offset));
    }

    /** One account: details, how much it has saved and sent, and the latest admin actions on it. */
    @GetMapping("/api/admin/users/{id}")
    public AdminUserDetail user(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                HttpServletRequest req, HttpServletResponse res) {
        adminId(me, req, res);
        return admin.user(id);
    }

    /** Suspends the account and ends its logins. Optional body: {"reason": "..."} (goes in the audit log). */
    @PostMapping("/api/admin/users/{id}/suspend")
    public AdminUserDetail suspend(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                   @Valid @RequestBody(required = false) SuspendRequest body,
                                   HttpServletRequest req, HttpServletResponse res) {
        return admin.suspend(adminId(me, req, res), id, body == null ? null : body.reason());
    }

    /** Lets a suspended or closed account log in again. */
    @PostMapping("/api/admin/users/{id}/reactivate")
    public AdminUserDetail reactivate(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                      HttpServletRequest req, HttpServletResponse res) {
        return admin.reactivate(adminId(me, req, res), id);
    }

    /** Makes the account an admin or an ordinary user, e.g. {"role": "admin"}. Ends its current logins. */
    @PutMapping("/api/admin/users/{id}/role")
    public AdminUserDetail changeRole(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                      @Valid @RequestBody RoleChangeRequest body,
                                      HttpServletRequest req, HttpServletResponse res) {
        return admin.changeRole(adminId(me, req, res), id, body.role());
    }

    /**
     * Sets a random temporary password and returns it, once. The user's logins end, and they must choose a new
     * password the next time they log in.
     */
    @PostMapping("/api/admin/users/{id}/password-reset")
    public PasswordResetResponse resetPassword(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                               HttpServletRequest req, HttpServletResponse res) {
        return admin.resetPassword(adminId(me, req, res), id);
    }

    /** Corrects the display name and/or email, e.g. {"email": "sam.smith@example.com"}. 409 if the email is taken. */
    @PatchMapping("/api/admin/users/{id}")
    public AdminUserDetail edit(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                @Valid @RequestBody AdminEditUserRequest body,
                                HttpServletRequest req, HttpServletResponse res) {
        return admin.edit(adminId(me, req, res), id, body);
    }

    /**
     * Deletes the account permanently, for example when the person emails to ask (UK GDPR erasure): the same as
     * DELETE /api/me with "permanent": true, plus an audit-log entry. 200 with the deleted account (its email and
     * name are now placeholders, and "deleted" is true). 409 for your own account or another admin.
     */
    @DeleteMapping("/api/admin/users/{id}")
    public AdminUserDetail delete(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                                  HttpServletRequest req, HttpServletResponse res) {
        return admin.delete(adminId(me, req, res), id);
    }

    /**
     * What admins have done, newest first. Example: GET /api/admin/audit?userId=2 (actions on account 2),
     * ?submissionId=5 (actions on hardware submission 5) or ?adminId=1 (actions by admin 1).
     */
    @GetMapping("/api/admin/audit")
    public AuditPage audit(@AuthenticationPrincipal AccountPrincipal me,
                           @RequestParam(name = "userId", required = false) Long userId,
                           @RequestParam(name = "submissionId", required = false) Long submissionId,
                           @RequestParam(name = "adminId", required = false) Long adminId,
                           @RequestParam(name = "limit", defaultValue = "50")
                           @Min(value = 1, message = "limit must be 1 to 100")
                           @Max(value = 100, message = "limit must be 1 to 100") int limit,
                           @RequestParam(name = "offset", defaultValue = "0")
                           @Min(value = 0, message = "offset must be 0 or more") int offset,
                           HttpServletRequest req, HttpServletResponse res) {
        adminId(me, req, res);
        return admin.audit(userId, submissionId, adminId, limit, offset);
    }
}
