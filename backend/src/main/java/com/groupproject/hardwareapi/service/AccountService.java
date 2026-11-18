package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.RegisterRequest;
import com.groupproject.hardwareapi.model.UserAccount;

import java.util.Optional;

/** Creating accounts and reading them back. Logging in itself is done by Spring Security (see AuthController). */
public interface AccountService {

    /**
     * Creates an account: tidies the email (trimmed, lower case) and display name (trimmed), and stores a BCrypt
     * hash of the password, never the password itself.
     * Throws EmailAlreadyUsedException (409) or InvalidFieldException (400).
     */
    UserAccount register(RegisterRequest request);

    /** The account if it still exists and isn't closed. */
    Optional<UserAccount> findActive(long userId);

    /** Records a successful login and returns the updated account. */
    UserAccount recordLogin(long userId);

    /** Changes the display name (already trimmed and validated) and returns the updated account. */
    UserAccount updateDisplayName(long userId, String displayName);

    /**
     * Changes the password after checking the current one.
     * Throws InvalidFieldException (400) if the current password is wrong, or the new one is too long or unchanged.
     */
    void changePassword(long userId, String currentPassword, String newPassword);

    /**
     * Deactivates the account after checking the password: nothing is deleted, every login ends, and logging in again
     * with the right password reactivates it (as can an admin). Throws InvalidFieldException (400) if the password is
     * wrong.
     */
    void closeAccount(long userId, String password);

    /**
     * Called by the login endpoint before the usual login checks: if this email belongs to an account its user
     * deactivated, and the password is right, reactivates it so the login can go ahead. True if it did. Accounts an
     * admin suspended, and deleted accounts, are never reactivated here.
     */
    boolean reactivateOnLogin(String email, String password);

    /**
     * Deletes the account permanently (UK GDPR erasure, see AccountErasure) after checking the password.
     * Throws InvalidFieldException (400) if the password is wrong, or ConflictException (409) for the last admin.
     */
    AccountErasure.Result deleteAccount(long userId, String password);
}
