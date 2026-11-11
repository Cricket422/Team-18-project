package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.AuditDao;
import com.groupproject.hardwareapi.dao.FeedbackDao;
import com.groupproject.hardwareapi.dao.SavedItemsDao;
import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dto.AdminEditUserRequest;
import com.groupproject.hardwareapi.dto.AdminUserDetail;
import com.groupproject.hardwareapi.dto.AdminUserPage;
import com.groupproject.hardwareapi.dto.AdminUserSummary;
import com.groupproject.hardwareapi.dto.AuditEntry;
import com.groupproject.hardwareapi.dto.AuditPage;
import com.groupproject.hardwareapi.dto.PasswordResetResponse;
import com.groupproject.hardwareapi.dto.PersonRef;
import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.AuditRow;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.model.UserFilter;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Service
public class AdminUserServiceImpl implements AdminUserService {

    static final String SUSPEND = "suspend";
    static final String REACTIVATE = "reactivate";
    static final String ROLE_CHANGE = "role_change";
    static final String PASSWORD_RESET = "password_reset";
    static final String ACCOUNT_EDIT = "account_edit";
    static final String ACCOUNT_DELETE = "account_delete";

    /** Letters and digits that can't be mistaken for each other when read aloud or copied (no 0/O, 1/l/I). */
    private static final String TEMP_PASSWORD_CHARS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserDao users;
    private final AuditDao audit;
    private final SavedItemsDao saved;
    private final FeedbackDao feedback;
    private final PasswordEncoder passwordEncoder;
    private final Transactions transactions;
    private final AccountErasure erasure;

    public AdminUserServiceImpl(UserDao users, AuditDao audit, SavedItemsDao saved, FeedbackDao feedback,
                                PasswordEncoder passwordEncoder, Transactions transactions, AccountErasure erasure) {
        this.users = users;
        this.audit = audit;
        this.saved = saved;
        this.feedback = feedback;
        this.passwordEncoder = passwordEncoder;
        this.transactions = transactions;
        this.erasure = erasure;
    }

    // ------------------------------------------------------------------ reading

    @Override
    public AdminUserPage users(UserFilter filter) {
        List<AdminUserSummary> items = users.search(filter).stream().map(AdminUserSummary::of).toList();
        return new AdminUserPage(users.count(filter), filter.limit(), filter.offset(), items);
    }

    @Override
    public AdminUserDetail user(long userId) {
        UserAccount account = find(userId);
        return new AdminUserDetail(AdminUserSummary.of(account), saved.findComputers(userId).size(),
                saved.findApps(userId).size(), feedback.findByUser(userId).size(),
                entries(audit.find(userId, null, null, 20, 0)));
    }

    @Override
    public AuditPage audit(Long targetUserId, Long submissionId, Long byAdminId, int limit, int offset) {
        return new AuditPage(audit.count(targetUserId, submissionId, byAdminId), limit, offset,
                entries(audit.find(targetUserId, submissionId, byAdminId, limit, offset)));
    }

    // ------------------------------------------------------------------ changes

    @Override
    public AdminUserDetail suspend(long adminId, long userId, String reason) {
        UserAccount target = checkAllowed(adminId, userId, SUSPEND);
        // a self-deactivated account is suspended too, so logging in again can't reactivate it
        if (target.active() || target.selfDeactivated()) {
            transactions.run(() -> {
                users.setActive(userId, false, Clocks.now());
                return audit.record(adminId, SUSPEND, userId, null, reason == null ? null : "reason: " + reason);
            });
        }
        return user(userId);
    }

    @Override
    public AdminUserDetail reactivate(long adminId, long userId) {
        UserAccount target = checkAllowed(adminId, userId, REACTIVATE);
        if (!target.active()) {
            transactions.run(() -> {
                users.setActive(userId, true, target.sessionsValidFrom());   // old logins stay ended
                return audit.record(adminId, REACTIVATE, userId, null, null);
            });
        }
        return user(userId);
    }

    @Override
    public AdminUserDetail changeRole(long adminId, long userId, String role) {
        UserAccount target = checkAllowed(adminId, userId, ROLE_CHANGE);
        if (target.role().equals(role)) {
            return user(userId);
        }
        if (UserAccount.ROLE_ADMIN.equals(role) && !target.active()) {
            throw new ConflictException("Reactivate this account before making it an admin");
        }
        if (target.isAdmin() && target.active() && users.countActiveAdmins() <= 1) {
            throw new ConflictException("This is the last admin, so it can't be demoted");
        }
        transactions.run(() -> {
            users.setRole(userId, role, Clocks.now());        // ends their logins, so the new role applies cleanly
            return audit.record(adminId, ROLE_CHANGE, userId, null, "role " + target.role() + " -> " + role);
        });
        return user(userId);
    }

    @Override
    public PasswordResetResponse resetPassword(long adminId, long userId) {
        checkAllowed(adminId, userId, PASSWORD_RESET);
        String temporary = temporaryPassword();
        transactions.run(() -> {
            users.updatePasswordHash(userId, passwordEncoder.encode(temporary), true, Clocks.now());
            return audit.record(adminId, PASSWORD_RESET, userId, null, "temporary password set");   // never the password
        });
        return new PasswordResetResponse(userId, temporary, true);
    }

    @Override
    public AdminUserDetail edit(long adminId, long userId, AdminEditUserRequest request) {
        UserAccount target = checkAllowed(adminId, userId, ACCOUNT_EDIT);
        List<String> changes = new ArrayList<>();
        boolean newName = request.displayName() != null && !request.displayName().equals(target.displayName());
        boolean newEmail = request.email() != null && !request.email().equalsIgnoreCase(target.email());
        if (newName) {
            changes.add("name '" + target.displayName() + "' -> '" + request.displayName() + "'");
        }
        if (newEmail) {
            changes.add("email " + target.email() + " -> " + request.email());
        }
        if (!changes.isEmpty()) {
            transactions.run(() -> {
                if (newName) {
                    users.updateDisplayName(userId, request.displayName());
                }
                if (newEmail) {
                    users.updateEmail(userId, request.email(), Clocks.now());   // throws 409 if the email is taken
                }
                return audit.record(adminId, ACCOUNT_EDIT, userId, null, String.join("; ", changes));
            });
        }
        return user(userId);
    }

    @Override
    public AdminUserDetail delete(long adminId, long userId) {
        UserAccount target = checkAllowed(adminId, userId, ACCOUNT_DELETE);
        if (!target.isErased()) {
            transactions.run(() -> {
                AccountErasure.Result removed = erasure.erase(userId);
                // counts only: the log must not hold the details that were just deleted
                return audit.record(adminId, ACCOUNT_DELETE, userId, null, "deleted on request: "
                        + removed.savedItems() + " saved computers/apps, " + removed.builds() + " builds, "
                        + removed.wishlistItems() + " wishlist items removed; " + removed.feedbackAnonymised()
                        + " feedback reports anonymised");
            });
        }
        return user(userId);
    }

    // ------------------------------------------------------------------ rules and helpers

    private UserAccount find(long userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("No account with id " + userId));
    }

    /** The account, if this admin may do this to it (see the class comment for the rules). */
    private UserAccount checkAllowed(long adminId, long userId, String action) {
        UserAccount target = find(userId);
        if (userId == adminId) {
            throw new ConflictException("You can't do this to your own account. Use your account settings instead.");
        }
        if (target.isErased() && !action.equals(ACCOUNT_DELETE)) {
            throw new ConflictException("This account has been deleted, so it can't be changed.");
        }
        if (target.isAdmin() && !action.equals(ROLE_CHANGE)) {
            throw new ConflictException(target.displayName() + " is an admin. Remove their admin role first.");
        }
        return target;
    }

    /** 16 random characters in groups of four, e.g. "k7Qm-3xTa-Rp9w-Hs2E". */
    static String temporaryPassword() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(TEMP_PASSWORD_CHARS.charAt(RANDOM.nextInt(TEMP_PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }

    private List<AuditEntry> entries(List<AuditRow> rows) {
        Map<Long, PersonRef> people = new HashMap<>();
        Function<Long, PersonRef> person = id -> id == null ? null : people.computeIfAbsent(id,
                k -> users.findById(k).map(u -> new PersonRef(u.userId(), u.displayName(), u.email()))
                        .orElse(new PersonRef(k, null, null)));
        return rows.stream()
                .map(r -> new AuditEntry(r.auditId(), r.action(), person.apply(r.adminId()),
                        person.apply(r.targetUserId()), r.submissionId(), r.details(), r.createdAt()))
                .toList();
    }
}
