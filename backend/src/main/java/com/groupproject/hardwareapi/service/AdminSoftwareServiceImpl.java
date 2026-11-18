package com.groupproject.hardwareapi.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.groupproject.hardwareapi.dao.AuditDao;
import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dao.SoftwareSubmissionDao;
import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.EntryIssue;
import com.groupproject.hardwareapi.dto.PersonRef;
import com.groupproject.hardwareapi.dto.SoftwareEntry;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Platform;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Requirements;
import com.groupproject.hardwareapi.dto.SoftwareExport;
import com.groupproject.hardwareapi.dto.SoftwareOptions;
import com.groupproject.hardwareapi.dto.SoftwareSubmissionDetail;
import com.groupproject.hardwareapi.dto.SoftwareSubmissionPage;
import com.groupproject.hardwareapi.dto.SoftwareSubmissionSummary;
import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.exception.EntryNotReadyException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.AppRequirementRow;
import com.groupproject.hardwareapi.model.CatalogueApp;
import com.groupproject.hardwareapi.model.SoftwareSubmissionRow;
import com.groupproject.hardwareapi.model.SubmissionRow;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.groupproject.hardwareapi.service.SoftwareEntryValidator.APP_TYPES;
import static com.groupproject.hardwareapi.service.SoftwareEntryValidator.CATEGORIES;
import static com.groupproject.hardwareapi.service.SoftwareEntryValidator.OSES;

@Service
public class AdminSoftwareServiceImpl implements AdminSoftwareService {

    /** The export file's layout; the pipeline refuses files with a version it doesn't know. */
    static final int EXPORT_FORMAT_VERSION = 1;

    /** Its own mapper, so how entries are stored doesn't depend on the API's JSON settings. */
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final SoftwareSubmissionDao submissions;
    private final SoftwareEntryValidator validator;
    private final CatalogueDao catalogue;
    private final ComponentDao components;
    private final UserDao users;
    private final AuditDao audit;
    private final Transactions transactions;

    public AdminSoftwareServiceImpl(SoftwareSubmissionDao submissions, SoftwareEntryValidator validator,
                                    CatalogueDao catalogue, ComponentDao components, UserDao users, AuditDao audit,
                                    Transactions transactions) {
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
    public SoftwareSubmissionPage list(Set<String> statuses, int limit, int offset) {
        markImported();
        People people = new People();
        List<SoftwareSubmissionSummary> items = submissions.list(statuses, limit, offset).stream()
                .map(r -> {
                    SoftwareEntry e = entry(r);
                    int issues = r.status().equals(SubmissionRow.IMPORTED) ? 0 : validator.check(e).size();
                    return new SoftwareSubmissionSummary(r.submissionId(), r.kind(), r.appName(), r.appId(),
                            e.category(), r.status(), issues, people.of(r.createdBy()), r.updatedAt(),
                            people.of(r.approvedBy()), r.approvedAt());
                })
                .toList();
        return new SoftwareSubmissionPage(submissions.count(statuses), limit, offset, items);
    }

    @Override
    public SoftwareSubmissionDetail get(long submissionId) {
        markImported();
        return detail(find(submissionId));
    }

    @Override
    public SoftwareEntry current(int appId) {
        CatalogueApp app = catalogue.findApp(appId)
                .orElseThrow(() -> new NotFoundException("No application with id " + appId));
        Function<String, String> cpuId = idsByName("cpu");
        Function<String, String> gpuId = idsByName("gpu");
        Map<String, AppRequirementRow> byOs = app.requirements().stream()
                .collect(Collectors.toMap(AppRequirementRow::os, Function.identity()));
        List<Platform> platforms = new ArrayList<>();
        for (String os : OSES) {
            AppRequirementRow row = byOs.get(os);
            if (row == null) {
                platforms.add(new Platform(os, null, null, null, null, null, null, null, null));
                continue;
            }
            boolean native_ = SoftwareText.runsNatively(row.availability());
            String versions = row.osVersions();
            Boolean appleOnly = null;
            if (versions != null && versions.contains("Apple silicon only")) {
                appleOnly = true;
                if (versions.endsWith(SoftwareText.APPLE_SILICON_ONLY)) {
                    versions = versions.substring(0, versions.length() - SoftwareText.APPLE_SILICON_ONLY.length());
                }
            }
            platforms.add(new Platform(os, row.availability(), versions, null, native_ ? appleOnly : null,
                    native_ ? requirements(row, true, cpuId, gpuId) : null,
                    native_ ? requirements(row, false, cpuId, gpuId) : null, row.notes(), row.sourceUrl()));
        }
        String link = app.requirements().stream().map(AppRequirementRow::sourceUrl).filter(Objects::nonNull)
                .findFirst().orElse(null);
        return new SoftwareEntry(SoftwareSubmissionRow.EDIT, app.appId(), app.appName(), app.category(), null, null,
                link, platforms);
    }

    private static Requirements requirements(AppRequirementRow row, boolean minimum, Function<String, String> cpuId,
                                             Function<String, String> gpuId) {
        SoftwareText.CpuFields cpu = SoftwareText.readCpu(minimum ? row.minCpu() : row.recCpu(), cpuId);
        SoftwareText.GpuFields gpu = SoftwareText.readGpu(minimum ? row.minGpu() : row.recGpu(), gpuId);
        Requirements r = new Requirements(cpu.text(), cpu.componentIds(), cpu.cores(), cpu.avx2(),
                minimum ? row.minRamGb() : row.recRamGb(), gpu.text(), gpu.componentIds(),
                minimum ? row.minVramGb() : row.recVramGb(), gpu.directX(), gpu.certified(),
                minimum ? row.minStorageGb() : row.recStorageGb(), null);
        return SoftwareEntryValidator.isEmpty(r) ? null : r;
    }

    private Function<String, String> idsByName(String type) {
        Map<String, String> ids = new HashMap<>();
        for (ComponentSummary c : components.listComponents(type)) {
            ids.putIfAbsent(c.name(), c.componentId());
        }
        return ids::get;
    }

    @Override
    public SoftwareOptions options() {
        return new SoftwareOptions(List.of("new", "edit"), sorted(CATEGORIES), sorted(APP_TYPES), OSES,
                List.of("Native", "Command line only", "Browser", "Not available"), List.of(9, 10, 11, 12));
    }

    private static List<String> sorted(Set<String> values) {
        return values.stream().sorted().toList();
    }

    // ------------------------------------------------------------------ changes

    @Override
    public SoftwareSubmissionDetail create(long adminId, SoftwareEntry body) {
        SoftwareEntry entry = normalise(body);
        markImported();   // an app's earlier submission may have just been imported, freeing its name
        SoftwareSubmissionRow row = transactions.run(() -> {
            SoftwareSubmissionRow created = submissions.create(entry.kind(), entry.appName(), appId(entry),
                    json(entry), adminId);
            audit.record(adminId, "software_create", null, created.submissionId(), describe(entry));
            return created;
        });
        return detail(row);
    }

    @Override
    public SoftwareSubmissionDetail update(long adminId, long submissionId, SoftwareEntry body) {
        SoftwareEntry entry = normalise(body);
        SoftwareSubmissionRow current = notImported(submissionId, "changed");
        SoftwareSubmissionRow row = transactions.run(() -> {
            SoftwareSubmissionRow updated = submissions.update(submissionId, entry.kind(), entry.appName(),
                    appId(entry), json(entry), adminId).orElseThrow(() -> notFound(submissionId));
            audit.record(adminId, "software_update", null, submissionId, describe(entry)
                    + (current.status().equals(SubmissionRow.APPROVED) ? ", back to draft" : ""));
            return updated;
        });
        return detail(row);
    }

    @Override
    public SoftwareSubmissionDetail approve(long adminId, long submissionId) {
        SoftwareSubmissionRow current = notImported(submissionId, "approved again");
        if (current.status().equals(SubmissionRow.APPROVED)) {
            return detail(current);
        }
        List<EntryIssue> issues = validator.check(entry(current));
        if (!issues.isEmpty()) {
            throw new EntryNotReadyException(issues);
        }
        SoftwareSubmissionRow row = transactions.run(() -> {
            SoftwareSubmissionRow approved = submissions.approve(submissionId, adminId)
                    .orElseThrow(() -> notFound(submissionId));
            audit.record(adminId, "software_approve", null, submissionId, describe(entry(current)));
            return approved;
        });
        return detail(row);
    }

    @Override
    public void delete(long adminId, long submissionId) {
        SoftwareSubmissionRow current = notImported(submissionId, "deleted");
        transactions.run(() -> {
            if (!submissions.delete(submissionId)) {
                throw notFound(submissionId);
            }
            return audit.record(adminId, "software_delete", null, submissionId,
                    describe(entry(current)) + " (" + current.status() + ")");
        });
    }

    @Override
    public SoftwareExport export(long adminId) {
        markImported();
        People people = new People();
        List<SoftwareExport.Item> items = new ArrayList<>();
        List<SoftwareExport.Skipped> skipped = new ArrayList<>();
        for (SoftwareSubmissionRow r : submissions.list(Set.of(SubmissionRow.APPROVED), 1000, 0)) {
            SoftwareEntry e = entry(r);
            List<EntryIssue> issues = validator.check(e);       // checked again: things may have changed since approval
            if (!issues.isEmpty()) {
                skipped.add(new SoftwareExport.Skipped(r.submissionId(), r.appName(), issues));
                continue;
            }
            PersonRef approver = people.of(r.approvedBy());
            items.add(new SoftwareExport.Item(r.submissionId(), r.kind(), r.appId(),
                    approver == null ? null : approver.email(), r.approvedAt(), validator.partNames(e), e));
        }
        PersonRef me = people.of(adminId);
        audit.record(adminId, "software_export", null, null,
                items.size() + " approved entr" + (items.size() == 1 ? "y" : "ies") + " exported"
                        + (skipped.isEmpty() ? "" : ", " + skipped.size() + " skipped"));
        return new SoftwareExport(EXPORT_FORMAT_VERSION, Clocks.now(), me == null ? null : me.email(), items, skipped);
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Approved entries the catalogue now shows have been imported by the pipeline: a new app whose name is in the
     * catalogue (recording the ID it was given), or an edit whose app's requirements now match the entry.
     */
    private void markImported() {
        for (SoftwareSubmissionRow r : submissions.list(Set.of(SubmissionRow.APPROVED), 1000, 0)) {
            if (r.kind().equals(SoftwareSubmissionRow.NEW)) {
                catalogue.findAppIdByName(r.appName()).ifPresent(id -> submissions.markImported(r.submissionId(), id));
            } else if (r.appId() != null) {
                SoftwareEntry e = entry(r);
                catalogue.findApp(r.appId())
                        .filter(app -> Objects.equals(app.category(), e.category())
                                && SoftwareText.sameRows(SoftwareText.rows(e, validator::partName), app.requirements()))
                        .ifPresent(app -> submissions.markImported(r.submissionId(), app.appId()));
            }
        }
    }

    private SoftwareSubmissionRow find(long submissionId) {
        return submissions.find(submissionId).orElseThrow(() -> notFound(submissionId));
    }

    private SoftwareSubmissionRow notImported(long submissionId, String verb) {
        markImported();
        SoftwareSubmissionRow row = find(submissionId);
        if (row.status().equals(SubmissionRow.IMPORTED)) {
            throw new ConflictException("This entry is already in the catalogue (app " + row.appId()
                    + "), so it can't be " + verb + " here. Start a new edit of the app instead.");
        }
        return row;
    }

    private static NotFoundException notFound(long submissionId) {
        return new NotFoundException("No software submission with id " + submissionId);
    }

    /** Only an edit is tied to an app before it's imported. */
    private static Integer appId(SoftwareEntry e) {
        return SoftwareSubmissionRow.EDIT.equals(e.kind()) ? e.appId() : null;
    }

    private static String describe(SoftwareEntry e) {
        return "'" + e.appName() + "' (" + (SoftwareSubmissionRow.EDIT.equals(e.kind())
                ? "edit of app " + e.appId() : "new app") + ")";
    }

    private SoftwareSubmissionDetail detail(SoftwareSubmissionRow r) {
        People people = new People();
        SoftwareEntry e = entry(r);
        boolean imported = r.status().equals(SubmissionRow.IMPORTED);
        List<EntryIssue> issues = imported ? List.of() : validator.check(e);
        List<AppRequirementRow> current = r.kind().equals(SoftwareSubmissionRow.EDIT) && r.appId() != null && !imported
                ? catalogue.findApp(r.appId()).map(CatalogueApp::requirements).orElse(null) : null;
        return new SoftwareSubmissionDetail(r.submissionId(), r.status(), r.kind(), r.appId(), e, issues,
                SoftwareText.rows(e, validator::partName), current, people.of(r.createdBy()), r.createdAt(),
                people.of(r.updatedBy()), r.updatedAt(), people.of(r.approvedBy()), r.approvedAt(), r.importedAt());
    }

    // ------------------------------------------------------------------ tidying what admins type

    /** Trims every text field, turns blanks into null, and drops empty part lists, so "" and null mean the same. */
    static SoftwareEntry normalise(SoftwareEntry e) {
        List<Platform> platforms = e.platforms() == null ? null : e.platforms().stream()
                .map(p -> p == null ? null : new Platform(clean(p.os()), clean(p.availability()),
                        clean(p.osVersions()), p.minOsVersion(), p.appleSiliconOnly(), normalise(p.minimum()),
                        normalise(p.recommended()), clean(p.notes()), clean(p.sourceUrl())))
                .toList();
        return new SoftwareEntry(clean(e.kind()), e.appId(), clean(e.appName()), clean(e.category()),
                clean(e.appType()), clean(e.notes()), clean(e.sourceUrl()), platforms);
    }

    private static Requirements normalise(Requirements r) {
        if (r == null) {
            return null;
        }
        return new Requirements(clean(r.cpuText()), clean(r.cpuComponentIds()), r.cpuCores(), r.avx2(), r.ramGb(),
                clean(r.gpuText()), clean(r.gpuComponentIds()), r.vramGb(), r.directX(), r.certifiedGpu(),
                r.storageGb(), r.ssd());
    }

    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }

    private static List<String> clean(List<String> ids) {
        if (ids == null) {
            return null;
        }
        List<String> kept = ids.stream().map(AdminSoftwareServiceImpl::clean).filter(Objects::nonNull).toList();
        return kept.isEmpty() ? null : kept;
    }

    private static String json(SoftwareEntry entry) {
        try {
            return JSON.writeValueAsString(entry);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Couldn't store a software entry", e);
        }
    }

    private static SoftwareEntry entry(SoftwareSubmissionRow row) {
        try {
            return JSON.readValue(row.entryJson(), SoftwareEntry.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored software entry " + row.submissionId() + " is unreadable", e);
        }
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
