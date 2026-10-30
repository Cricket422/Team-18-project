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
}
