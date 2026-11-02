package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.DuplicateModelException;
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

/** Hardware submissions kept in a list, for the "in-memory" profile. Mirrors {@link SqlSubmissionDao}. */
@Repository
@Profile("in-memory")
public class InMemorySubmissionDao implements SubmissionDao {

    private final List<SubmissionRow> rows = new ArrayList<>();
    private long nextId = 1;

    private void checkModelFree(String model, long exceptId) {
        if (rows.stream().anyMatch(r -> r.submissionId() != exceptId && r.model().equalsIgnoreCase(model))) {
            throw new DuplicateModelException(model);
        }
    }

    @Override
    public synchronized SubmissionRow create(String model, String entryJson, long adminId) {
        checkModelFree(model, -1);
        OffsetDateTime now = now();
        SubmissionRow row = new SubmissionRow(nextId++, model, entryJson, SubmissionRow.DRAFT, adminId, now, adminId,
                now, null, null, null, null);
        rows.add(row);
        return row;
    }

    @Override
    public synchronized Optional<SubmissionRow> find(long submissionId) {
        return rows.stream().filter(r -> r.submissionId() == submissionId).findFirst();
    }

    private Stream<SubmissionRow> matching(Set<String> statuses) {
        return rows.stream().filter(r -> statuses == null || statuses.isEmpty() || statuses.contains(r.status()));
    }

    @Override
    public synchronized List<SubmissionRow> list(Set<String> statuses, int limit, int offset) {
        return matching(statuses)
                .sorted(Comparator.comparing(SubmissionRow::updatedAt).thenComparingLong(SubmissionRow::submissionId)
                        .reversed())
                .skip(offset).limit(limit).toList();
    }

    @Override
    public synchronized int count(Set<String> statuses) {
        return (int) matching(statuses).count();
    }

    private Optional<SubmissionRow> change(long submissionId, Set<String> fromStatuses, UnaryOperator<SubmissionRow> f) {
        for (int i = 0; i < rows.size(); i++) {
            SubmissionRow r = rows.get(i);
            if (r.submissionId() == submissionId && fromStatuses.contains(r.status())) {
                SubmissionRow changed = f.apply(r);
                rows.set(i, changed);
                return Optional.of(changed);
            }
        }
        return Optional.empty();
    }

    @Override
    public synchronized Optional<SubmissionRow> update(long submissionId, String model, String entryJson, long adminId) {
        if (find(submissionId).filter(r -> !r.status().equals(SubmissionRow.IMPORTED)).isPresent()) {
            checkModelFree(model, submissionId);
        }
        return change(submissionId, Set.of(SubmissionRow.DRAFT, SubmissionRow.APPROVED), r -> new SubmissionRow(
                r.submissionId(), model, entryJson, SubmissionRow.DRAFT, r.createdBy(), r.createdAt(), adminId, now(),
                null, null, null, null));
    }

    @Override
    public synchronized Optional<SubmissionRow> approve(long submissionId, long adminId) {
        return change(submissionId, Set.of(SubmissionRow.DRAFT), r -> new SubmissionRow(r.submissionId(), r.model(),
                r.entryJson(), SubmissionRow.APPROVED, r.createdBy(), r.createdAt(), r.updatedBy(), now(), adminId,
                now(), null, null));
    }

    @Override
    public synchronized Optional<SubmissionRow> markImported(long submissionId, String computerId) {
        return change(submissionId, Set.of(SubmissionRow.APPROVED), r -> new SubmissionRow(r.submissionId(), r.model(),
                r.entryJson(), SubmissionRow.IMPORTED, r.createdBy(), r.createdAt(), r.updatedBy(), now(),
                r.approvedBy(), r.approvedAt(), computerId, now()));
    }

    @Override
    public synchronized boolean delete(long submissionId) {
        return rows.removeIf(r -> r.submissionId() == submissionId && !r.status().equals(SubmissionRow.IMPORTED));
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
