package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.SoftwareSubmissionRow;
import com.groupproject.hardwareapi.model.SubmissionRow;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/** Software submissions kept in a list, for the "in-memory" profile. Mirrors {@link SqlSoftwareSubmissionDao}. */
@Repository
@Profile("in-memory")
public class InMemorySoftwareSubmissionDao implements SoftwareSubmissionDao {

    private final List<SoftwareSubmissionRow> rows = new ArrayList<>();
    private long nextId = 1;

    /** Like the partial unique index: one open (not imported) submission per name, ignoring case. */
    private void checkNameFree(String appName, long exceptId) {
        if (rows.stream().anyMatch(r -> r.submissionId() != exceptId && !r.status().equals(SubmissionRow.IMPORTED)
                && r.appName().equalsIgnoreCase(appName))) {
            throw SqlSoftwareSubmissionDao.nameTaken(appName);
        }
    }

    @Override
    public synchronized SoftwareSubmissionRow create(String kind, String appName, Integer appId, String entryJson,
                                                     long adminId) {
        checkNameFree(appName, -1);
        OffsetDateTime now = now();
        SoftwareSubmissionRow row = new SoftwareSubmissionRow(nextId++, kind, appName, appId, entryJson,
                SubmissionRow.DRAFT, adminId, now, adminId, now, null, null, null);
        rows.add(row);
        return row;
    }

    @Override
    public synchronized Optional<SoftwareSubmissionRow> find(long submissionId) {
        return rows.stream().filter(r -> r.submissionId() == submissionId).findFirst();
    }

    private Stream<SoftwareSubmissionRow> matching(Set<String> statuses) {
        return rows.stream().filter(r -> statuses == null || statuses.isEmpty() || statuses.contains(r.status()));
    }

    @Override
    public synchronized List<SoftwareSubmissionRow> list(Set<String> statuses, int limit, int offset) {
        return matching(statuses)
                .sorted(Comparator.comparing(SoftwareSubmissionRow::updatedAt)
                        .thenComparingLong(SoftwareSubmissionRow::submissionId).reversed())
                .skip(offset).limit(limit).toList();
    }

    @Override
    public synchronized int count(Set<String> statuses) {
        return (int) matching(statuses).count();
    }

    private Optional<SoftwareSubmissionRow> change(long submissionId, Set<String> fromStatuses,
                                                   UnaryOperator<SoftwareSubmissionRow> f) {
        for (int i = 0; i < rows.size(); i++) {
            SoftwareSubmissionRow r = rows.get(i);
            if (r.submissionId() == submissionId && fromStatuses.contains(r.status())) {
                SoftwareSubmissionRow changed = f.apply(r);
                rows.set(i, changed);
                return Optional.of(changed);
            }
        }
        return Optional.empty();
    }

    @Override
    public synchronized Optional<SoftwareSubmissionRow> update(long submissionId, String kind, String appName,
                                                               Integer appId, String entryJson, long adminId) {
        if (find(submissionId).filter(r -> !r.status().equals(SubmissionRow.IMPORTED)).isPresent()) {
            checkNameFree(appName, submissionId);
        }
        return change(submissionId, Set.of(SubmissionRow.DRAFT, SubmissionRow.APPROVED),
                r -> new SoftwareSubmissionRow(r.submissionId(), kind, appName, appId, entryJson, SubmissionRow.DRAFT,
                        r.createdBy(), r.createdAt(), adminId, now(), null, null, null));
    }

    @Override
    public synchronized Optional<SoftwareSubmissionRow> approve(long submissionId, long adminId) {
        return change(submissionId, Set.of(SubmissionRow.DRAFT), r -> new SoftwareSubmissionRow(r.submissionId(),
                r.kind(), r.appName(), r.appId(), r.entryJson(), SubmissionRow.APPROVED, r.createdBy(), r.createdAt(),
                r.updatedBy(), now(), adminId, now(), null));
    }

    @Override
    public synchronized Optional<SoftwareSubmissionRow> markImported(long submissionId, int appId) {
        return change(submissionId, Set.of(SubmissionRow.APPROVED), r -> new SoftwareSubmissionRow(r.submissionId(),
                r.kind(), r.appName(), appId, r.entryJson(), SubmissionRow.IMPORTED, r.createdBy(), r.createdAt(),
                r.updatedBy(), now(), r.approvedBy(), r.approvedAt(), now()));
    }

    @Override
    public synchronized boolean delete(long submissionId) {
        return rows.removeIf(r -> r.submissionId() == submissionId && !r.status().equals(SubmissionRow.IMPORTED));
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
