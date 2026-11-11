package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.AuditDao;
import com.groupproject.hardwareapi.dao.FeedbackDao;
import com.groupproject.hardwareapi.dao.SavedBuildDao;
import com.groupproject.hardwareapi.dao.SavedItemsDao;
import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dao.WishlistDao;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.FeedbackCommentRow;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.UserAccount;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Deletes an account for UK GDPR (the "right to erasure"), whether the user asked on the website or an admin did it
 * for them. Everything happens in one transaction, so it's all done or none of it is:
 * <ol>
 *   <li>Their saved computers, apps, PC builds (with their history) and wishlist are deleted.</li>
 *   <li>Their feedback is kept, because it can still help improve the data, but it's cut off from them: obvious
 *       personal details in it (their name and email, other emails, phone numbers, postcodes) are blanked by
 *       {@link PersonalDetailsRedactor}, the same goes for replies and notes on it, the link to their account and any
 *       contact email are removed, and it's marked for an admin to check the rest of the text by hand.</li>
 *   <li>Feedback assigned to them (if they were an admin) goes back to the queue unassigned.</li>
 *   <li>The account row itself stays, so the audit log and other records still point at something, but its email,
 *       name and password are replaced, it's closed, and all its logins end.</li>
 *   <li>Audit-log entries about them that could hold their old name, email or a suspension reason are blanked.</li>
 * </ol>
 * The rules about who may delete which account are in AccountService and AdminUserService; this only does it.
 */
@Component
public class AccountErasure {

    private static final int MAX_SUBJECT = 200;
    private static final int MAX_MESSAGE = 5000;
    private static final int MAX_COMMENT = 5000;

    private final UserDao users;
    private final SavedItemsDao saved;
    private final SavedBuildDao builds;
    private final WishlistDao wishlist;
    private final FeedbackDao feedback;
    private final AuditDao audit;
    private final Transactions transactions;

    public AccountErasure(UserDao users, SavedItemsDao saved, SavedBuildDao builds, WishlistDao wishlist,
                          FeedbackDao feedback, AuditDao audit, Transactions transactions) {
        this.users = users;
        this.saved = saved;
        this.builds = builds;
        this.wishlist = wishlist;
        this.feedback = feedback;
        this.audit = audit;
        this.transactions = transactions;
    }

    /** What was removed, for the response and the audit log. Counts only: never the deleted details themselves. */
    public record Result(int savedItems, int builds, int wishlistItems, int feedbackAnonymised) {
    }

    /**
     * Erases the account. Doing it again to an account that's already been erased changes nothing.
     *
     * @throws NotFoundException if there's no such account
     */
    public Result erase(long userId) {
        return transactions.run(() -> {
            UserAccount account = users.findById(userId)
                    .orElseThrow(() -> new NotFoundException("No account with id " + userId));
            if (account.isErased()) {
                return new Result(0, 0, 0, 0);
            }
            List<String> names = List.of(account.displayName());
            List<String> emails = List.of(account.email());

            int anonymised = 0;
            for (FeedbackRow f : feedback.findBySender(userId, account.email())) {
                for (FeedbackCommentRow c : feedback.findComments(f.feedbackId(), true)) {
                    String body = PersonalDetailsRedactor.redact(c.body(), names, emails, MAX_COMMENT);
                    if (!body.equals(c.body())) {
                        feedback.updateCommentBody(c.commentId(), body);
                    }
                }
                feedback.anonymise(f.feedbackId(),
                        PersonalDetailsRedactor.redact(f.subject(), names, emails, MAX_SUBJECT),
                        PersonalDetailsRedactor.redact(f.message(), names, emails, MAX_MESSAGE));
                anonymised++;
            }
            feedback.unassignAdmin(userId);

            int savedItems = saved.deleteAllForUser(userId);
            int savedBuilds = builds.deleteAllForUser(userId);
            int wishlistItems = wishlist.deleteAllForUser(userId);

            OffsetDateTime now = Clocks.now();
            users.erase(userId, now);
            audit.eraseDetails(userId);   // after users.erase: PostgreSQL only allows it for an erased account
            return new Result(savedItems, savedBuilds, wishlistItems, anonymised);
        });
    }
}
