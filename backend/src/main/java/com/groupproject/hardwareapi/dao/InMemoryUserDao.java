package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.EmailAlreadyUsedException;
import com.groupproject.hardwareapi.model.UserAccount;
import com.groupproject.hardwareapi.model.UserFilter;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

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
                true, now(), null, false, null, null, false);
        accounts.put(account.userId(), account);
        return account;
    }

    /** Builds a changed copy of an account; {@code change} receives the current one. */
    private void change(long userId, UnaryOperator<UserAccount> change) {
        accounts.computeIfPresent(userId, (id, a) -> change.apply(a));
    }

    @Override
    public void recordLogin(long userId) {
        change(userId, a -> new UserAccount(a.userId(), a.email(), a.passwordHash(), a.displayName(), a.role(),
                a.active(), a.createdAt(), now(), a.mustChangePassword(), a.sessionsValidFrom(), a.erasedAt(), a.selfDeactivated()));
    }

    @Override
    public void updateDisplayName(long userId, String displayName) {
        change(userId, a -> new UserAccount(a.userId(), a.email(), a.passwordHash(), displayName, a.role(),
                a.active(), a.createdAt(), a.lastLoginAt(), a.mustChangePassword(), a.sessionsValidFrom(), a.erasedAt(), a.selfDeactivated()));
    }

    @Override
    public void updatePasswordHash(long userId, String passwordHash, boolean mustChangePassword,
                                   OffsetDateTime sessionsValidFrom) {
        change(userId, a -> new UserAccount(a.userId(), a.email(), passwordHash, a.displayName(), a.role(),
                a.active(), a.createdAt(), a.lastLoginAt(), mustChangePassword, sessionsValidFrom, a.erasedAt(), a.selfDeactivated()));
    }

    @Override
    public void deactivate(long userId, OffsetDateTime sessionsValidFrom) {
        change(userId, a -> new UserAccount(a.userId(), a.email(), a.passwordHash(), a.displayName(), a.role(),
                false, a.createdAt(), a.lastLoginAt(), a.mustChangePassword(), sessionsValidFrom, a.erasedAt(), true));
    }

    @Override
    public synchronized boolean reactivateSelf(long userId) {
        UserAccount a = accounts.get(userId);
        if (a == null || !a.selfDeactivated()) {
            return false;
        }
        change(userId, x -> new UserAccount(x.userId(), x.email(), x.passwordHash(), x.displayName(), x.role(), true,
                x.createdAt(), x.lastLoginAt(), x.mustChangePassword(), x.sessionsValidFrom(), x.erasedAt(), false));
        return true;
    }

    @Override
    public synchronized void erase(long userId, OffsetDateTime at) {
        change(userId, a -> new UserAccount(a.userId(), UserAccount.erasedEmail(a.userId()),
                UserAccount.ERASED_PASSWORD_HASH, UserAccount.ERASED_NAME, UserAccount.ROLE_USER, false, a.createdAt(),
                null, false, at, at, false));
    }

    private Stream<UserAccount> matching(UserFilter f) {
        String q = f.query() == null || f.query().isBlank() ? null : f.query().trim().toLowerCase(Locale.ROOT);
        return accounts.values().stream()
                .filter(a -> q == null || a.email().toLowerCase(Locale.ROOT).contains(q)
                        || a.displayName().toLowerCase(Locale.ROOT).contains(q))
                .filter(a -> f.role() == null || f.role().equals(a.role()))
                .filter(a -> f.active() == null || f.active() == a.active());
    }

    @Override
    public List<UserAccount> search(UserFilter filter) {
        return matching(filter).sorted(Comparator.comparingLong(UserAccount::userId))
                .skip(filter.offset()).limit(filter.limit()).toList();
    }

    @Override
    public int count(UserFilter filter) {
        return (int) matching(filter).count();
    }

    @Override
    public int countActiveAdmins() {
        return (int) accounts.values().stream().filter(a -> a.isAdmin() && a.active()).count();
    }

    @Override
    public void setActive(long userId, boolean active, OffsetDateTime sessionsValidFrom) {
        change(userId, a -> new UserAccount(a.userId(), a.email(), a.passwordHash(), a.displayName(), a.role(),
                active, a.createdAt(), a.lastLoginAt(), a.mustChangePassword(), sessionsValidFrom, a.erasedAt(), false));
    }

    @Override
    public void setRole(long userId, String role, OffsetDateTime sessionsValidFrom) {
        change(userId, a -> new UserAccount(a.userId(), a.email(), a.passwordHash(), a.displayName(), role,
                a.active(), a.createdAt(), a.lastLoginAt(), a.mustChangePassword(), sessionsValidFrom, a.erasedAt(), a.selfDeactivated()));
    }

    @Override
    public synchronized void updateEmail(long userId, String email, OffsetDateTime sessionsValidFrom) {
        if (findByEmail(email).filter(other -> other.userId() != userId).isPresent()) {
            throw new EmailAlreadyUsedException(email);
        }
        change(userId, a -> new UserAccount(a.userId(), email, a.passwordHash(), a.displayName(), a.role(),
                a.active(), a.createdAt(), a.lastLoginAt(), a.mustChangePassword(), sessionsValidFrom, a.erasedAt(), a.selfDeactivated()));
    }

    /** Only for the demo accounts: makes an existing account an admin. */
    synchronized void makeAdmin(long userId) {
        setRole(userId, UserAccount.ROLE_ADMIN, null);
    }

    // PostgreSQL keeps microseconds, so do the same
    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
