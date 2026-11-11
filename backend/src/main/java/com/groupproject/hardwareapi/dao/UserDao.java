package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.model.UserFilter;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Accounts in app.user_account. Same pattern as the catalogue: {@link SqlUserDao} (PostgreSQL) and
 * {@link InMemoryUserDao} ("in-memory" profile, lost on restart), checked against each other by UserDaoContractTest.
 */
public interface UserDao {

    /** The account with this email, ignoring upper/lower case. Includes closed accounts. */
    Optional<UserAccount> findByEmail(String email);

    /** The account with this ID. Includes closed accounts. */
    Optional<UserAccount> findById(long userId);

    /**
     * Creates an ordinary (role "user"), active account.
     *
     * @throws EmailAlreadyUsedException if any account already has this email, ignoring case
     */
    UserAccount create(String email, String passwordHash, String displayName);

    /** Sets last_login_at to now. */
    void recordLogin(long userId);

    /** Changes the display name. */
    void updateDisplayName(long userId, String displayName);

    /**
     * Replaces the stored password hash.
     *
     * @param mustChangePassword true when an admin set a temporary password
     * @param sessionsValidFrom  logins from before this are ended
     */
    void updatePasswordHash(long userId, String passwordHash, boolean mustChangePassword,
                            OffsetDateTime sessionsValidFrom);

    /**
     * The user deactivates their own account: is_active = false, marked as deactivated by the user (so logging in
     * again can reactivate it, see {@link #reactivateSelf}), and logins from before {@code sessionsValidFrom} end.
     * The row and everything saved are kept.
     */
    void deactivate(long userId, OffsetDateTime sessionsValidFrom);

    /**
     * Reactivates an account the user deactivated themselves. Does nothing, and returns false, for any other account,
     * such as one an admin suspended or a deleted one. Logins from before the deactivation stay ended.
     */
    boolean reactivateSelf(long userId);

    /**
     * Deletes the account's personal details (UK GDPR erasure) but keeps the row, so feedback and the audit log still
     * point somewhere: the email becomes {@link UserAccount#erasedEmail}, the name {@link UserAccount#ERASED_NAME},
     * and the password can never match again. The account is made an inactive ordinary user, its logins end, its
     * one-time email/password tokens are deleted and erased_at is set to {@code at}. Its saved items are deleted by
     * their own DAOs (see AccountErasure).
     */
    void erase(long userId, OffsetDateTime at);

    // ------------------------------------------------------------------ for admins

    /** Accounts matching the filter, oldest first. Applies the filter's limit and offset. */
    List<UserAccount> search(UserFilter filter);

    /** How many accounts match the filter in total (ignoring limit and offset). */
    int count(UserFilter filter);

    /** How many active admins there are. */
    int countActiveAdmins();

    /**
     * An admin suspends or reactivates an account; logins from before {@code sessionsValidFrom} are ended. Either way
     * it's no longer marked as deactivated by the user, so a suspended account can't reactivate itself.
     */
    void setActive(long userId, boolean active, OffsetDateTime sessionsValidFrom);

    /** Makes the account a "user" or an "admin"; logins from before {@code sessionsValidFrom} are ended. */
    void setRole(long userId, String role, OffsetDateTime sessionsValidFrom);

    /**
     * Changes the email (and marks it unverified); logins from before {@code sessionsValidFrom} are ended.
     *
     * @throws EmailAlreadyUsedException if another account has this email, ignoring case
     */
    void updateEmail(long userId, String email, OffsetDateTime sessionsValidFrom);
}
