package com.groupproject.hardwareapi.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.groupproject.hardwareapi.dao.AuditDao;
import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dao.SubmissionDao;
import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.EntryIssue;
import com.groupproject.hardwareapi.dto.HardwareEntry;
import com.groupproject.hardwareapi.dto.HardwareExport;
import com.groupproject.hardwareapi.dto.HardwareOptions;
import com.groupproject.hardwareapi.dto.PersonRef;
import com.groupproject.hardwareapi.dto.SubmissionDetail;
import com.groupproject.hardwareapi.dto.SubmissionPage;
import com.groupproject.hardwareapi.dto.SubmissionSummary;
import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.exception.EntryNotReadyException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.SubmissionRow;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import static com.groupproject.hardwareapi.service.HardwareEntryValidator.FORM_FACTORS;
import static com.groupproject.hardwareapi.service.HardwareEntryValidator.GPU_UPGRADES;
import static com.groupproject.hardwareapi.service.HardwareEntryValidator.OSES;
import static com.groupproject.hardwareapi.service.HardwareEntryValidator.RAM_UPGRADES;
import static com.groupproject.hardwareapi.service.HardwareEntryValidator.STORAGE_TYPES;
import static com.groupproject.hardwareapi.service.HardwareEntryValidator.STORAGE_UPGRADES;
import static com.groupproject.hardwareapi.service.HardwareEntryValidator.WIFI;
import static com.groupproject.hardwareapi.service.HardwareEntryValidator.WINDOWS_EDITIONS;

@Service
public class AdminHardwareServiceImpl implements AdminHardwareService {

    /** The export file's layout; the pipeline refuses files with a version it doesn't know. */
    static final int EXPORT_FORMAT_VERSION = 1;

    /** Its own mapper, so how entries are stored doesn't depend on the API's JSON settings. */
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final SubmissionDao submissions;
    private final HardwareEntryValidator validator;
    private final CatalogueDao catalogue;
    private final ComponentDao components;
    private final UserDao users;
    private final AuditDao audit;
    private final Transactions transactions;

    public AdminHardwareServiceImpl(SubmissionDao submissions, HardwareEntryValidator validator, CatalogueDao catalogue,
                                    ComponentDao components, UserDao users, AuditDao audit, Transactions transactions) {
        this.submissions = submissions;
        this.validator = validator;
        this.catalogue = catalogue;
        this.components = components;
        this.users = users;
        this.audit = audit;
        this.transactions = transactions;
    }

    // ------------------------------------------------------------------ reading

    @Override
    public SubmissionPage list(Set<String> statuses, int limit, int offset) {
        markImported();
        People people = new People();
        List<SubmissionSummary> items = submissions.list(statuses, limit, offset).stream()
                .map(r -> {
                    HardwareEntry e = entry(r);
                    int issues = r.status().equals(SubmissionRow.IMPORTED) ? 0 : validator.check(e).size();
                    return new SubmissionSummary(r.submissionId(), e.brand(), r.model(), r.status(), issues,
                            people.of(r.createdBy()), r.updatedAt(), people.of(r.approvedBy()), r.approvedAt(),
                            r.computerId());
                })
                .toList();
        return new SubmissionPage(submissions.count(statuses), limit, offset, items);
    }

    @Override
    public SubmissionDetail get(long submissionId) {
        markImported();
        return detail(find(submissionId));
    }

    @Override
    public HardwareOptions options() {
        return new HardwareOptions(sorted(FORM_FACTORS), sorted(OSES), sorted(WINDOWS_EDITIONS), sorted(STORAGE_TYPES),
                new TreeMap<>(RAM_UPGRADES), new TreeMap<>(STORAGE_UPGRADES),
                new TreeMap<>(GPU_UPGRADES), sorted(WIFI), List.of("high", "medium", "low"));
    }

    // ------------------------------------------------------------------ changes

    @Override
    public SubmissionDetail create(long adminId, HardwareEntry entry) {
        SubmissionRow row = transactions.run(() -> {
            SubmissionRow created = submissions.create(entry.model(), json(entry), adminId);
            audit.record(adminId, "hardware_create", null, created.submissionId(), "'" + entry.model() + "'");
            return created;
        });
        return detail(row);
    }

    @Override
    public SubmissionDetail update(long adminId, long submissionId, HardwareEntry entry) {
        SubmissionRow current = notImported(submissionId, "changed");
        SubmissionRow row = transactions.run(() -> {
            SubmissionRow updated = submissions.update(submissionId, entry.model(), json(entry), adminId)
                    .orElseThrow(() -> notFound(submissionId));
            audit.record(adminId, "hardware_update", null, submissionId, "'" + entry.model() + "'"
                    + (current.status().equals(SubmissionRow.APPROVED) ? ", back to draft" : ""));
            return updated;
        });
        return detail(row);
    }

    @Override
    public SubmissionDetail approve(long adminId, long submissionId) {
        SubmissionRow current = notImported(submissionId, "approved again");
        if (current.status().equals(SubmissionRow.APPROVED)) {
            return detail(current);
        }
        List<EntryIssue> issues = validator.check(entry(current));
        if (!issues.isEmpty()) {
            throw new EntryNotReadyException(issues);
        }
        SubmissionRow row = transactions.run(() -> {
            SubmissionRow approved = submissions.approve(submissionId, adminId).orElseThrow(() -> notFound(submissionId));
            audit.record(adminId, "hardware_approve", null, submissionId, "'" + current.model() + "'");
            return approved;
        });
        return detail(row);
    }

    @Override
    public void delete(long adminId, long submissionId) {
        SubmissionRow current = notImported(submissionId, "deleted");
        transactions.run(() -> {
            if (!submissions.delete(submissionId)) {
                throw notFound(submissionId);
            }
            return audit.record(adminId, "hardware_delete", null, submissionId,
                    "'" + current.model() + "' (" + current.status() + ")");
        });
    }

    @Override
    public HardwareExport export(long adminId) {
        markImported();
        People people = new People();
        List<HardwareExport.Item> items = new ArrayList<>();
        List<HardwareExport.Skipped> skipped = new ArrayList<>();
        for (SubmissionRow r : submissions.list(Set.of(SubmissionRow.APPROVED), 1000, 0)) {
            HardwareEntry e = entry(r);
            List<EntryIssue> issues = validator.check(e);       // checked again: things may have changed since approval
            if (!issues.isEmpty()) {
                skipped.add(new HardwareExport.Skipped(r.submissionId(), r.model(), issues));
                continue;
            }
            String cpuName = components.findComponent(e.cpuComponentId()).map(ComponentSummary::name).orElseThrow();
            String gpuName = e.gpuComponentId() == null ? null
                    : components.findComponent(e.gpuComponentId()).map(ComponentSummary::name).orElseThrow();
            PersonRef approver = people.of(r.approvedBy());
            items.add(new HardwareExport.Item(r.submissionId(), approver == null ? null : approver.email(),
                    r.approvedAt(), cpuName, gpuName, e));
        }
        PersonRef me = people.of(adminId);
        audit.record(adminId, "hardware_export", null, null,
                items.size() + " approved entr" + (items.size() == 1 ? "y" : "ies") + " exported"
                        + (skipped.isEmpty() ? "" : ", " + skipped.size() + " skipped"));
        return new HardwareExport(EXPORT_FORMAT_VERSION, Clocks.now(), me == null ? null : me.email(), items, skipped);
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Approved entries whose model is now in the catalogue have been imported by the pipeline: record which
     * computer each became.
     */
    private void markImported() {
        for (SubmissionRow r : submissions.list(Set.of(SubmissionRow.APPROVED), 1000, 0)) {
            catalogue.findComputerIdByModel(r.model()).ifPresent(id -> submissions.markImported(r.submissionId(), id));
        }
    }

    private SubmissionRow find(long submissionId) {
        return submissions.find(submissionId).orElseThrow(() -> notFound(submissionId));
    }

    private SubmissionRow notImported(long submissionId, String verb) {
        markImported();
        SubmissionRow row = find(submissionId);
        if (row.status().equals(SubmissionRow.IMPORTED)) {
            throw new ConflictException("This entry is already in the catalogue as " + row.computerId()
                    + ", so it can't be " + verb + " here. Change the pipeline's data instead.");
        }
        return row;
    }

    private static NotFoundException notFound(long submissionId) {
        return new NotFoundException("No hardware submission with id " + submissionId);
    }

    private SubmissionDetail detail(SubmissionRow r) {
        People people = new People();
        HardwareEntry e = entry(r);
        List<EntryIssue> issues = r.status().equals(SubmissionRow.IMPORTED) ? List.of() : validator.check(e);
        return new SubmissionDetail(r.submissionId(), r.status(), e, issues, people.of(r.createdBy()), r.createdAt(),
                people.of(r.updatedBy()), r.updatedAt(), people.of(r.approvedBy()), r.approvedAt(), r.computerId(),
                r.importedAt());
    }

    private static String json(HardwareEntry entry) {
        try {
            return JSON.writeValueAsString(entry);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Couldn't store a hardware entry", e);
        }
    }

    private static HardwareEntry entry(SubmissionRow row) {
        try {
            return JSON.readValue(row.entryJson(), HardwareEntry.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored hardware entry " + row.submissionId() + " is unreadable", e);
        }
    }

    private static List<String> sorted(Set<String> values) {
        return values.stream().sorted().toList();
    }

    /** Looks people up once per request. */
    private final class People {
        private final Map<Long, Optional<PersonRef>> cache = new HashMap<>();

        PersonRef of(Long userId) {
            if (userId == null) {
                return null;
            }
            return cache.computeIfAbsent(userId, id -> users.findById(id)
                    .map(u -> new PersonRef(u.userId(), u.displayName(), u.email()))).orElse(new PersonRef(userId, null, null));
        }
    }
}
