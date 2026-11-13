package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.AuditRow;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** The audit log kept in a list, for the "in-memory" profile. Mirrors {@link SqlAuditDao}. */
@Repository
@Profile("in-memory")
public class InMemoryAuditDao implements AuditDao {

    private final List<AuditRow> rows = new ArrayList<>();
    private long nextId = 1;

    @Override
    public synchronized AuditRow record(long adminId, String action, Long targetUserId, Long submissionId,
                                        String details) {
        AuditRow row = new AuditRow(nextId++, adminId, action, targetUserId, submissionId, details,
                OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        rows.add(row);
        return row;
    }

    private Stream<AuditRow> matching(Long targetUserId, Long submissionId, Long adminId) {
        return rows.stream()
                .filter(r -> targetUserId == null || Objects.equals(r.targetUserId(), targetUserId))
                .filter(r -> submissionId == null || Objects.equals(r.submissionId(), submissionId))
                .filter(r -> adminId == null || r.adminId() == adminId);
    }

    @Override
    public synchronized List<AuditRow> find(Long targetUserId, Long submissionId, Long adminId, int limit, int offset) {
        return matching(targetUserId, submissionId, adminId)
                .sorted(Comparator.comparing(AuditRow::createdAt).thenComparingLong(AuditRow::auditId).reversed())
                .skip(offset).limit(limit).toList();
    }

    @Override
    public synchronized int count(Long targetUserId, Long submissionId, Long adminId) {
        return (int) matching(targetUserId, submissionId, adminId).count();
    }

    @Override
    public synchronized int eraseDetails(long userId) {
        int changed = 0;
        for (int i = 0; i < rows.size(); i++) {
            AuditRow r = rows.get(i);
            if (Objects.equals(r.targetUserId(), userId) && ERASABLE.contains(r.action()) && r.details() != null
                    && !r.details().equals(ERASED_DETAILS)) {
                rows.set(i, new AuditRow(r.auditId(), r.adminId(), r.action(), r.targetUserId(), r.submissionId(),
                        ERASED_DETAILS, r.createdAt()));
                changed++;
            }
        }
        return changed;
    }

    /** As app.erase_audit_details() in PostgreSQL: the actions whose details can name the person. */
    private static final Set<String> ERASABLE = Set.of("account_edit", "suspend");
}
