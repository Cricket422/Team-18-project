package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.PcPartDao;
import com.groupproject.hardwareapi.dao.SavedBuildDao;
import com.groupproject.hardwareapi.dto.BuildChange;
import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.BuildSoftwareCheck;
import com.groupproject.hardwareapi.dto.BuildSoftwareRequest;
import com.groupproject.hardwareapi.dto.BuildUpgradeAdvice;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.dto.SaveBuildRequest;
import com.groupproject.hardwareapi.dto.SavedApp;
import com.groupproject.hardwareapi.dto.SavedBuild;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.BuildChangeRow;
import com.groupproject.hardwareapi.model.BuildEdit;
import com.groupproject.hardwareapi.model.BuildPartRef;
import com.groupproject.hardwareapi.model.SavedBuildRow;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

@Service
public class SavedBuildServiceImpl implements SavedBuildService {

    private final SavedBuildDao builds;
    private final BuildService buildService;
    private final BuildSoftwareService softwareService;
    private final SavedItemsService savedItems;
    private final PcPartDao pcParts;
    private final BuildUpgradeService upgradeService;

    /** What to call each slot in a history line. */
    static final Map<String, String> SLOT_NAMES = Map.of("cpu", "CPU", "motherboard", "Motherboard", "ram", "RAM",
            "gpu", "Graphics card", "psu", "Power supply", "case", "Case", "cooler", "CPU cooler", "storage", "Storage");

    public SavedBuildServiceImpl(SavedBuildDao builds, BuildService buildService, BuildSoftwareService softwareService,
                                 SavedItemsService savedItems, PcPartDao pcParts,
                                 BuildUpgradeService upgradeService) {
        this.pcParts = pcParts;
        this.upgradeService = upgradeService;
        this.builds = builds;
        this.buildService = buildService;
        this.softwareService = softwareService;
        this.savedItems = savedItems;
    }

    @Override
    public List<SavedBuild> builds(long userId) {
        return builds.findBuilds(userId).stream().map(this::describe).toList();
    }

    @Override
    public SavedBuild build(long userId, long buildId) {
        return describe(own(userId, buildId));
    }

    @Override
    public SavedBuild add(long userId, SaveBuildRequest request) {
        List<BuildPartRef> parts = parts(request);
        if (builds.findBuilds(userId).size() >= MAX_BUILDS) {
            throw new InvalidFieldException("name", "you can save at most " + MAX_BUILDS + " builds");
        }
        return describe(builds.addBuild(userId, request.name().trim(), parts));
    }

    @Override
    public SavedBuild update(long userId, long buildId, SaveBuildRequest request) {
        SavedBuildRow before = own(userId, buildId);   // 404 before any 400 about the parts
        String name = request.name().trim();
        List<BuildPartRef> parts = parts(request);
        List<BuildEdit> edits = BuildEdits.diff(before.name(), before.parts(), name, parts);
        if (!edits.isEmpty() && !builds.updateBuild(userId, buildId, name, parts, edits)) {
            throw notFound(buildId);
        }
        return build(userId, buildId);
    }

    @Override
    public List<BuildChange> history(long userId, long buildId) {
        own(userId, buildId);
        List<BuildChangeRow> rows = builds.findChanges(userId, buildId);
        Map<String, PcPart> names = pcParts.findParts(rows.stream()
                .flatMap(r -> Stream.of(r.edit().oldPartId(), r.edit().newPartId())).filter(Objects::nonNull)
                .distinct().toList());
        return rows.stream().map(r -> change(r, names)).toList();
    }

    @Override
    public void remove(long userId, long buildId) {
        if (!builds.removeBuild(userId, buildId)) {
            throw notFound(buildId);
        }
    }

    @Override
    public BuildUpgradeAdvice upgrades(long userId, long buildId, String app, String os, String target, int limit) {
        return upgradeService.advise(request(own(userId, buildId)), app, os, target, limit);
    }

    @Override
    public BuildSoftwareCheck software(long userId, long buildId, String os) {
        BuildRequest b = request(own(userId, buildId));
        List<String> apps = savedItems.apps(userId).stream().map(SavedApp::appName).toList();
        return softwareService.check(new BuildSoftwareRequest(b.cpu(), b.motherboard(), b.ram(), b.gpu(), b.psu(),
                b.pcCase(), b.cooler(), b.storage(), os, apps));
    }

    // ------------------------------------------------------------------ helpers

    private static BuildChange change(BuildChangeRow row, Map<String, PcPart> parts) {
        BuildEdit e = row.edit();
        BuildChange.PartName oldPart = name(e.oldPartId(), parts);
        BuildChange.PartName newPart = name(e.newPartId(), parts);
        String slot = e.slot() == null ? null : SLOT_NAMES.getOrDefault(e.slot(), e.slot());
        String summary = switch (e.change()) {
            case "created" -> "Saved as \u201c" + e.newName() + "\u201d";
            case "renamed" -> "Renamed from \u201c" + e.oldName() + "\u201d to \u201c" + e.newName() + "\u201d";
            case "added" -> slot + ": added " + newPart.name();
            case "removed" -> slot + ": removed " + oldPart.name();
            default -> slot + ": " + newPart.name() + " replaced " + oldPart.name();
        };
        return new BuildChange(row.changeId(), row.changedAt(), e.change(), e.slot(), oldPart, newPart, e.oldName(),
                e.newName(), summary);
    }

    private static BuildChange.PartName name(String partId, Map<String, PcPart> parts) {
        if (partId == null) {
            return null;
        }
        PcPart part = parts.get(partId.toLowerCase(java.util.Locale.ROOT));
        return part == null ? new BuildChange.PartName(partId, "a part no longer in the data", false)
                : new BuildChange.PartName(part.partId(), part.name(), part.active());
    }

    private SavedBuildRow own(long userId, long buildId) {
        return builds.findBuild(userId, buildId).orElseThrow(() -> notFound(buildId));
    }

    private static NotFoundException notFound(long buildId) {
        return new NotFoundException("You haven't saved a build with id " + buildId);
    }

    /** Checks every ID (400 naming the field, as in the build check) and turns them into rows to store. */
    private List<BuildPartRef> parts(SaveBuildRequest request) {
        BuildChecks.Parts p = buildService.lookUp(request.build());
        List<BuildPartRef> refs = new ArrayList<>();
        add(refs, "cpu", single(p.cpu()));
        add(refs, "motherboard", single(p.motherboard()));
        add(refs, "ram", p.ram());
        add(refs, "gpu", single(p.gpu()));
        add(refs, "psu", single(p.psu()));
        add(refs, "case", single(p.pcCase()));
        add(refs, "cooler", single(p.cooler()));
        add(refs, "storage", p.storage());
        if (refs.isEmpty()) {
            throw new InvalidFieldException("cpu", "add at least one part to save a build");
        }
        return refs;
    }

    private static List<PcPart> single(PcPart part) {
        return part == null ? List.of() : List.of(part);
    }

    private static void add(List<BuildPartRef> refs, String slot, List<? extends PcPart> parts) {
        int position = 0;
        for (PcPart part : parts) {
            if (part != null) {
                refs.add(new BuildPartRef(slot, position++, part.partId()));
            }
        }
    }

    private SavedBuild describe(SavedBuildRow row) {
        BuildCheckResult check = buildService.check(request(row));
        List<String> retired = check.parts().values().stream().flatMap(List::stream)
                .filter(p -> !p.active()).map(PcPart::name).toList();
        return new SavedBuild(row.buildId(), row.name(), check, retired, row.createdAt(), row.updatedAt());
    }

    /** The saved build as a build check request (also used by the wishlist's "fits my build"). */
    static BuildRequest request(SavedBuildRow row) {
        return new BuildRequest(one(row, "cpu"), one(row, "motherboard"), all(row, "ram"), one(row, "gpu"),
                one(row, "psu"), one(row, "case"), one(row, "cooler"), all(row, "storage"));
    }

    private static String one(SavedBuildRow row, String slot) {
        List<String> ids = all(row, slot);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static List<String> all(SavedBuildRow row, String slot) {
        return row.parts().stream().filter(p -> p.slot().equals(slot)).map(BuildPartRef::partId).toList();
    }
}
