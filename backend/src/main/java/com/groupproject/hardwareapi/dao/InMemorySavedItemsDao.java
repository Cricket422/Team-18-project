package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.SavedAppRow;
import com.groupproject.hardwareapi.model.SavedComputerRow;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Saved computers and apps kept in lists, for the "in-memory" profile. Mirrors {@link SqlSavedItemsDao}. */
@Repository
@Profile("in-memory")
public class InMemorySavedItemsDao implements SavedItemsDao {

    private record Owned<T>(long userId, T row) { }

    private final List<Owned<SavedComputerRow>> computers = new ArrayList<>();
    private final List<Owned<SavedAppRow>> apps = new ArrayList<>();
    private long nextComputerId = 1;

    @Override
    public synchronized List<SavedComputerRow> findComputers(long userId) {
        return computers.stream().filter(o -> o.userId() == userId).map(Owned::row)
                .sorted(Comparator.comparing((SavedComputerRow c) -> !c.primary())   // primary first
                        .thenComparing(SavedComputerRow::addedAt)
                        .thenComparingLong(SavedComputerRow::userComputerId))
                .toList();
    }

    @Override
    public synchronized Optional<SavedComputerRow> findComputer(long userId, long userComputerId) {
        return computers.stream()
                .filter(o -> o.userId() == userId && o.row().userComputerId() == userComputerId)
                .map(Owned::row).findFirst();
    }

    @Override
    public synchronized SavedComputerRow addComputer(long userId, String computerId, String nickname, BigDecimal ramGb,
                                                     BigDecimal storageGb, boolean primary) {
        if (primary) {
            setPrimary(userId, -1);
        }
        SavedComputerRow row = new SavedComputerRow(nextComputerId++, computerId, nickname, ramGb, storageGb, primary,
                now());
        computers.add(new Owned<>(userId, row));
        return row;
    }

    @Override
    public synchronized boolean updateComputer(long userId, long userComputerId, String nickname, BigDecimal ramGb,
                                               BigDecimal storageGb) {
        return replace(userId, userComputerId, c -> new SavedComputerRow(c.userComputerId(), c.computerId(), nickname,
                ramGb, storageGb, c.primary(), c.addedAt()));
    }

    @Override
    public synchronized boolean makePrimary(long userId, long userComputerId) {
        if (findComputer(userId, userComputerId).isEmpty()) {
            return false;
        }
        setPrimary(userId, userComputerId);
        return true;
    }

    @Override
    public synchronized boolean removeComputer(long userId, long userComputerId) {
        Optional<SavedComputerRow> removed = findComputer(userId, userComputerId);
        if (removed.isEmpty()) {
            return false;
        }
        computers.removeIf(o -> o.userId() == userId && o.row().userComputerId() == userComputerId);
        if (removed.get().primary()) {
            computers.stream().filter(o -> o.userId() == userId).map(Owned::row)
                    .min(Comparator.comparing(SavedComputerRow::addedAt).thenComparingLong(SavedComputerRow::userComputerId))
                    .ifPresent(oldest -> setPrimary(userId, oldest.userComputerId()));
        }
        return true;
    }

    @Override
    public synchronized List<SavedAppRow> findApps(long userId) {
        return apps.stream().filter(o -> o.userId() == userId).map(Owned::row)
                .sorted(Comparator.comparing(SavedAppRow::addedAt).thenComparingInt(SavedAppRow::appId))
                .toList();
    }

    @Override
    public synchronized boolean addApp(long userId, int appId) {
        if (apps.stream().anyMatch(o -> o.userId() == userId && o.row().appId() == appId)) {
            return false;
        }
        apps.add(new Owned<>(userId, new SavedAppRow(appId, now())));
        return true;
    }

    @Override
    public synchronized boolean removeApp(long userId, int appId) {
        return apps.removeIf(o -> o.userId() == userId && o.row().appId() == appId);
    }

    /** Marks one computer primary and every other one of this user's not ({@code -1} = none). */
    private void setPrimary(long userId, long userComputerId) {
        for (int i = 0; i < computers.size(); i++) {
            Owned<SavedComputerRow> o = computers.get(i);
            if (o.userId() == userId) {
                SavedComputerRow c = o.row();
                computers.set(i, new Owned<>(userId, new SavedComputerRow(c.userComputerId(), c.computerId(),
                        c.nickname(), c.ramGb(), c.storageGb(), c.userComputerId() == userComputerId, c.addedAt())));
            }
        }
    }

    private boolean replace(long userId, long userComputerId,
                            java.util.function.UnaryOperator<SavedComputerRow> change) {
        for (int i = 0; i < computers.size(); i++) {
            Owned<SavedComputerRow> o = computers.get(i);
            if (o.userId() == userId && o.row().userComputerId() == userComputerId) {
                computers.set(i, new Owned<>(userId, change.apply(o.row())));
                return true;
            }
        }
        return false;
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    @Override
    public synchronized int deleteAllForUser(long userId) {
        int before = computers.size() + apps.size();
        computers.removeIf(o -> o.userId() == userId);
        apps.removeIf(o -> o.userId() == userId);
        return before - computers.size() - apps.size();
    }
}
