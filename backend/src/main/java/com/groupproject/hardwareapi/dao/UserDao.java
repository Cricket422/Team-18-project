package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;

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

    /** Replaces the stored password hash. */
    void updatePasswordHash(long userId, String passwordHash);

    /** Closes the account (is_active = false). The row is kept, so feedback the user sent stays linked to it. */
    void deactivate(long userId);
}
