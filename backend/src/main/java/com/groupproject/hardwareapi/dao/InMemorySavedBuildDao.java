package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.model.BuildChangeRow;
import com.groupproject.hardwareapi.model.BuildEdit;
import com.groupproject.hardwareapi.model.BuildPartRef;
import com.groupproject.hardwareapi.model.SavedBuildRow;
import com.groupproject.hardwareapi.service.Clocks;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Saved PC builds kept in a list, for the "in-memory" profile. Mirrors {@link SqlSavedBuildDao}. */
@Repository
@Profile("in-memory")
public class InMemorySavedBuildDao implements SavedBuildDao {

    private record Owned(long userId, SavedBuildRow row) { }

    private record Change(long buildId, BuildChangeRow row) { }

    private final List<Owned> builds = new ArrayList<>();
    private final List<Change> changes = new ArrayList<>();
    private long nextId = 1;
    private long nextChangeId = 1;

    @Override
    public synchronized List<SavedBuildRow> findBuilds(long userId) {
        return builds.stream().filter(o -> o.userId() == userId).map(Owned::row)
                .sorted(Comparator.comparingLong(SavedBuildRow::buildId).reversed())
                .toList();
    }

    @Override
    public synchronized Optional<SavedBuildRow> findBuild(long userId, long buildId) {
        return builds.stream().filter(o -> o.userId() == userId && o.row().buildId() == buildId).map(Owned::row)
                .findFirst();
    }

    @Override
    public synchronized SavedBuildRow addBuild(long userId, String name, List<BuildPartRef> parts) {
        OffsetDateTime now = Clocks.now();
        SavedBuildRow row = new SavedBuildRow(nextId++, name, inBuildOrder(parts), now, now);
        builds.add(new Owned(userId, row));
        record(row.buildId(), List.of(BuildEdit.created(name)), now);
        return row;
    }

    @Override
    public synchronized boolean updateBuild(long userId, long buildId, String name, List<BuildPartRef> parts,
                                            List<BuildEdit> edits) {
        for (int i = 0; i < builds.size(); i++) {
            Owned o = builds.get(i);
            if (o.userId() == userId && o.row().buildId() == buildId) {
                OffsetDateTime now = Clocks.now();
                builds.set(i, new Owned(userId, new SavedBuildRow(buildId, name, inBuildOrder(parts),
                        o.row().createdAt(), now)));
                record(buildId, edits, now);
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized boolean removeBuild(long userId, long buildId) {
        boolean removed = builds.removeIf(o -> o.userId() == userId && o.row().buildId() == buildId);
        if (removed) {
            changes.removeIf(c -> c.buildId() == buildId);   // as ON DELETE CASCADE
        }
        return removed;
    }

    @Override
    public synchronized List<BuildChangeRow> findChanges(long userId, long buildId) {
        if (findBuild(userId, buildId).isEmpty()) {
            return List.of();
        }
        return changes.stream().filter(c -> c.buildId() == buildId).map(Change::row)
                .sorted(Comparator.comparing(BuildChangeRow::changedAt).reversed()
                        .thenComparingLong(BuildChangeRow::changeId))
                .toList();
    }

    private void record(long buildId, List<BuildEdit> edits, OffsetDateTime when) {
        for (BuildEdit e : edits) {
            changes.add(new Change(buildId, new BuildChangeRow(nextChangeId++, when, e)));
        }
    }

    /** By slot (in {@link PcPart#TYPES} order), then position, as the SQL version's ORDER BY. */
    private static List<BuildPartRef> inBuildOrder(List<BuildPartRef> parts) {
        return parts.stream()
                .sorted(Comparator.comparingInt((BuildPartRef p) -> PcPart.TYPES.indexOf(p.slot()))
                        .thenComparingInt(BuildPartRef::position))
                .toList();
    }

    @Override
    public synchronized int deleteAllForUser(long userId) {
        List<Long> ids = builds.stream().filter(o -> o.userId() == userId).map(o -> o.row().buildId()).toList();
        builds.removeIf(o -> o.userId() == userId);
        changes.removeIf(c -> ids.contains(c.buildId()));   // as ON DELETE CASCADE
        return ids.size();
    }
}
