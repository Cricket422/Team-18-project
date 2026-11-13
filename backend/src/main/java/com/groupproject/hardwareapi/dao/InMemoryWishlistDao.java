package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.WishlistRow;
import com.groupproject.hardwareapi.service.Clocks;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Wishlists kept in a list, for the "in-memory" profile. Mirrors {@link SqlWishlistDao}. */
@Repository
@Profile("in-memory")
public class InMemoryWishlistDao implements WishlistDao {

    private record Owned(long userId, WishlistRow row) { }

    private final List<Owned> items = new ArrayList<>();
    private long nextId = 1;

    @Override
    public synchronized List<WishlistRow> findItems(long userId) {
        return items.stream().filter(o -> o.userId() == userId).map(Owned::row)
                .sorted(Comparator.comparing(WishlistRow::addedAt).thenComparingLong(WishlistRow::itemId).reversed())
                .toList();
    }

    @Override
    public synchronized Optional<WishlistRow> findItem(long userId, long itemId) {
        return items.stream().filter(o -> o.userId() == userId && o.row().itemId() == itemId).map(Owned::row)
                .findFirst();
    }

    @Override
    public synchronized Optional<WishlistRow> findItemForPart(long userId, String partId) {
        String id = partId.toLowerCase(Locale.ROOT);
        return items.stream().filter(o -> o.userId() == userId && o.row().partId().equals(id)).map(Owned::row)
                .findFirst();
    }

    @Override
    public synchronized WishlistRow addItem(long userId, String partId, String note) {
        WishlistRow row = new WishlistRow(nextId++, partId.toLowerCase(Locale.ROOT), note, Clocks.now());
        items.add(new Owned(userId, row));
        return row;
    }

    @Override
    public synchronized boolean updateNote(long userId, long itemId, String note) {
        for (int i = 0; i < items.size(); i++) {
            Owned o = items.get(i);
            if (o.userId() == userId && o.row().itemId() == itemId) {
                WishlistRow r = o.row();
                items.set(i, new Owned(userId, new WishlistRow(r.itemId(), r.partId(), note, r.addedAt())));
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized boolean removeItem(long userId, long itemId) {
        return items.removeIf(o -> o.userId() == userId && o.row().itemId() == itemId);
    }

    @Override
    public synchronized int deleteAllForUser(long userId) {
        int before = items.size();
        items.removeIf(o -> o.userId() == userId);
        return before - items.size();
    }
}
