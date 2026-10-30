package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dto.RegisterRequest;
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

    public AccountServiceImpl(UserDao users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public UserAccount register(RegisterRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            // "72 characters" can be more than 72 bytes with accented letters or emoji
            throw new InvalidFieldException("password", "is too long (at most 72 bytes)");
        }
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
        return users.findById(userId).orElseThrow(() -> new NotFoundException("No account with id " + userId));
    }
}
