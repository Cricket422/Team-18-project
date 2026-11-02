package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Accounts kept in a map, for the "in-memory" profile. Everything is lost when the app stops.
 * Mirrors {@link SqlUserDao}, including the case-insensitive unique email.
 */
@Repository
@Profile("in-memory")
public class InMemoryUserDao implements UserDao {

    private final Map<Long, UserAccount> accounts = new ConcurrentHashMap<>();
    private long nextId = 1;

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        return accounts.values().stream().filter(a -> a.email().equalsIgnoreCase(email)).findFirst();
    }

    @Override
    public Optional<UserAccount> findById(long userId) {
        return Optional.ofNullable(accounts.get(userId));
    }

    @Override
    public synchronized UserAccount create(String email, String passwordHash, String displayName) {
        if (findByEmail(email).isPresent()) {
            throw new EmailAlreadyUsedException(email);
        }
        UserAccount account = new UserAccount(nextId++, email, passwordHash, displayName, UserAccount.ROLE_USER,
                true, now(), null);
        accounts.put(account.userId(), account);
        return account;
    }

    @Override
    public void recordLogin(long userId) {
        accounts.computeIfPresent(userId, (id, a) -> new UserAccount(a.userId(), a.email(), a.passwordHash(),
                a.displayName(), a.role(), a.active(), a.createdAt(), now()));
    }

    @Override
    public void updateDisplayName(long userId, String displayName) {
        accounts.computeIfPresent(userId, (id, a) -> new UserAccount(a.userId(), a.email(), a.passwordHash(),
                displayName, a.role(), a.active(), a.createdAt(), a.lastLoginAt()));
    }

    @Override
    public void updatePasswordHash(long userId, String passwordHash) {
        accounts.computeIfPresent(userId, (id, a) -> new UserAccount(a.userId(), a.email(), passwordHash,
                a.displayName(), a.role(), a.active(), a.createdAt(), a.lastLoginAt()));
    }

    @Override
    public void deactivate(long userId) {
        accounts.computeIfPresent(userId, (id, a) -> new UserAccount(a.userId(), a.email(), a.passwordHash(),
                a.displayName(), a.role(), false, a.createdAt(), a.lastLoginAt()));
    }

    /** Only for the demo accounts: makes an existing account an admin. */
    synchronized void makeAdmin(long userId) {
        accounts.computeIfPresent(userId, (id, a) -> new UserAccount(a.userId(), a.email(), a.passwordHash(),
                a.displayName(), UserAccount.ROLE_ADMIN, a.active(), a.createdAt(), a.lastLoginAt()));
    }

    // PostgreSQL keeps microseconds, so do the same
    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
