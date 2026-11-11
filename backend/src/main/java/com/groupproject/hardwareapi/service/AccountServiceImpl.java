package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dto.RegisterRequest;
import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.UserAccount;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

@Service
public class AccountServiceImpl implements AccountService {

    /** BCrypt only uses the first 72 bytes; longer passwords are refused rather than silently cut short. */
    static final int MAX_PASSWORD_BYTES = 72;

    private final UserDao users;
    private final PasswordEncoder passwordEncoder;
    private final AccountErasure erasure;

    public AccountServiceImpl(UserDao users, PasswordEncoder passwordEncoder, AccountErasure erasure) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.erasure = erasure;
    }

    @Override
    public UserAccount register(RegisterRequest request) {
        checkLength("password", request.password());
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String name = request.displayName().trim();
        return users.create(email, passwordEncoder.encode(request.password()), name);
    }

    @Override
    public Optional<UserAccount> findActive(long userId) {
        return users.findById(userId).filter(UserAccount::active);
    }

    @Override
    public UserAccount recordLogin(long userId) {
        users.recordLogin(userId);
        return load(userId);
    }

    @Override
    public UserAccount updateDisplayName(long userId, String displayName) {
        users.updateDisplayName(userId, displayName);
        return load(userId);
    }

    @Override
    public void changePassword(long userId, String currentPassword, String newPassword) {
        UserAccount account = load(userId);
        checkPassword(account, "currentPassword", currentPassword);
        checkLength("newPassword", newPassword);
        if (newPassword.equals(currentPassword)) {
            throw new InvalidFieldException("newPassword", "must be different from the current password");
        }
        // also ends this account's logins in other browsers (this one is renewed by the controller)
        users.updatePasswordHash(userId, passwordEncoder.encode(newPassword), false, Clocks.now());
    }

    @Override
    public void closeAccount(long userId, String password) {
        checkPassword(load(userId), "password", password);
        users.deactivate(userId, Clocks.now());   // also ends its logins in every browser
    }

    @Override
    public boolean reactivateOnLogin(String email, String password) {
        if (email == null || password == null) {
            return false;
        }
        return users.findByEmail(email.trim())
                .filter(UserAccount::selfDeactivated)                       // never a suspended or deleted account
                .filter(a -> passwordEncoder.matches(password, a.passwordHash()))
                .map(a -> users.reactivateSelf(a.userId()))
                .orElse(false);
    }

    @Override
    public AccountErasure.Result deleteAccount(long userId, String password) {
        UserAccount account = load(userId);
        checkPassword(account, "password", password);
        if (account.isAdmin() && account.active() && users.countActiveAdmins() <= 1) {
            throw new ConflictException("You're the last admin, so your account can't be deleted. "
                    + "Make someone else an admin first.");
        }
        return erasure.erase(userId);
    }

    private UserAccount load(long userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("No account with id " + userId));
    }

    private void checkPassword(UserAccount account, String field, String password) {
        if (!passwordEncoder.matches(password, account.passwordHash())) {
            throw new InvalidFieldException(field, "is incorrect");
        }
    }

    /** "72 characters" can be more than 72 bytes with accented letters or emoji. */
    private static void checkLength(String field, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new InvalidFieldException(field, "is too long (at most 72 bytes)");
        }
    }
}
