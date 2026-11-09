package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.PcPartDao;
import com.groupproject.hardwareapi.dto.BuildCheck;
import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.dto.PcPartMatch;
import com.groupproject.hardwareapi.dto.PcPartPage;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class BuildServiceImpl implements BuildService {

    private final PcPartDao parts;

    public BuildServiceImpl(PcPartDao parts) {
        this.parts = parts;
    }

    @Override
    public BuildCheckResult check(BuildRequest build) {
        BuildChecks.Parts chosen = resolve(build);
        List<BuildCheck> checks = BuildChecks.run(chosen);
        Map<String, List<PcPart>> used = new LinkedHashMap<>();
        addIfAny(used, "cpu", chosen.cpu());
        addIfAny(used, "motherboard", chosen.motherboard());
        if (!chosen.ram().isEmpty()) {
            used.put("ram", List.copyOf(chosen.ram()));
        }
        addIfAny(used, "gpu", chosen.gpu());
        addIfAny(used, "psu", chosen.psu());
        addIfAny(used, "case", chosen.pcCase());
        addIfAny(used, "cooler", chosen.cooler());
        if (!chosen.storage().isEmpty()) {
            used.put("storage", List.copyOf(chosen.storage()));
        }
        return new BuildCheckResult(BuildChecks.verdict(checks), checks, BuildChecks.missing(chosen), used);
    }

    @Override
    public PcPart get(String partId) {
        String id = partId == null ? "" : partId.trim();
        PcPart part = parts.findParts(List.of(id)).get(id.toLowerCase(Locale.ROOT));
        if (part == null) {
            throw new NotFoundException("No PC part with ID " + id);
        }
        return part;
    }

    @Override
    public PcPartPage search(String partType, String q, BuildRequest chosen, boolean showAll, int limit,
                             int offset) {
        List<String> words = q == null || q.isBlank() ? List.of()
                : Arrays.asList(q.toLowerCase(Locale.ROOT).trim().split("\\s+"));
        BuildChecks.Parts others = with(resolve(chosen), partType, null);
        List<BuildCheck> before = BuildChecks.run(others);

        List<PcPartMatch> matches = new ArrayList<>();
        for (PcPart candidate : parts.searchParts(partType, words)) {
            PcPartMatch match = match(others, before, candidate);
            if (showAll || !BuildChecks.WONT_WORK.equals(match.verdict())) {
                matches.add(match);
            }
        }
        matches.sort(Comparator.comparingInt(m -> m.verdict() == null ? 0 : RANK.get(m.verdict())));   // stable
        int from = Math.min(offset, matches.size());
        int to = Math.min(from + limit, matches.size());
        return new PcPartPage(matches.size(), limit, offset, List.copyOf(matches.subList(from, to)));
    }

    @Override
    public PcPartMatch fit(PcPart part, BuildRequest build) {
        BuildChecks.Parts others = with(resolve(build), part.partType(), null);
        return match(others, BuildChecks.run(others), part);
    }

    /** {@code candidate} in its slot among {@code others}, keeping only the checks it changes. */
    private static PcPartMatch match(BuildChecks.Parts others, List<BuildCheck> before, PcPart candidate) {
        List<BuildCheck> checks = new ArrayList<>(BuildChecks.run(with(others, candidate.partType(), candidate)));
        checks.removeAll(before);                                  // keep only the checks this part changes
        checks.removeIf(c -> c.check().equals("display"));         // a graphics card can still be added
        String verdict = checks.isEmpty() ? null : BuildChecks.verdict(checks);
        return new PcPartMatch(candidate, verdict, List.copyOf(checks));
    }

    private static final Map<String, Integer> RANK = Map.of(
            BuildChecks.WORKS, 0, BuildChecks.CHECK_NOTES, 1, BuildChecks.WONT_WORK, 2);

    /** {@code parts} with the slot for {@code type} set to {@code part} (null empties it; RAM and storage too). */
    static BuildChecks.Parts with(BuildChecks.Parts b, String type, PcPart part) {
        return new BuildChecks.Parts(
                type.equals("cpu") ? (PcPart.Cpu) part : b.cpu(),
                type.equals("motherboard") ? (PcPart.Motherboard) part : b.motherboard(),
                type.equals("ram") ? listOf((PcPart.Ram) part) : b.ram(),
                type.equals("gpu") ? (PcPart.Gpu) part : b.gpu(),
                type.equals("psu") ? (PcPart.Psu) part : b.psu(),
                type.equals("case") ? (PcPart.Case) part : b.pcCase(),
                type.equals("cooler") ? (PcPart.Cooler) part : b.cooler(),
                type.equals("storage") ? listOf((PcPart.Storage) part) : b.storage());
    }

    private static <T> List<T> listOf(T part) {
        return part == null ? List.of() : List.of(part);
    }

    @Override
    public BuildChecks.Parts lookUp(BuildRequest build) {
        return resolve(build);
    }

    /** Looks up every ID in the build; throws InvalidFieldException for one that's unknown or the wrong type. */
    private BuildChecks.Parts resolve(BuildRequest build) {
        List<String> ids = new ArrayList<>();
        for (String id : new String[] {build.cpu(), build.motherboard(), build.gpu(), build.psu(), build.pcCase(),
                build.cooler()}) {
            if (id != null && !id.isBlank()) {
                ids.add(id.trim());
            }
        }
        build.ram().forEach(id -> ids.add(id.trim()));
        build.storage().forEach(id -> ids.add(id.trim()));
        Map<String, PcPart> found = parts.findParts(ids);

        return new BuildChecks.Parts(
                one(found, "cpu", build.cpu(), PcPart.Cpu.class),
                one(found, "motherboard", build.motherboard(), PcPart.Motherboard.class),
                all(found, "ram", build.ram(), PcPart.Ram.class),
                one(found, "gpu", build.gpu(), PcPart.Gpu.class),
                one(found, "psu", build.psu(), PcPart.Psu.class),
                one(found, "case", build.pcCase(), PcPart.Case.class),
                one(found, "cooler", build.cooler(), PcPart.Cooler.class),
                all(found, "storage", build.storage(), PcPart.Storage.class));
    }

    private static <T extends PcPart> T one(Map<String, PcPart> found, String field, String id, Class<T> type) {
        return one(found, field, field, id, type);
    }

    private static <T extends PcPart> T one(Map<String, PcPart> found, String field, String kind, String id,
                                            Class<T> type) {
        if (id == null || id.isBlank()) {
            return null;
        }
        PcPart part = found.get(id.trim().toLowerCase(Locale.ROOT));
        if (part == null) {
            throw new InvalidFieldException(field, "no PC part with ID " + id.trim());
        }
        if (!type.isInstance(part)) {
            throw new InvalidFieldException(field, part.name() + " is a " + part.partType() + ", not a " + kind);
        }
        return type.cast(part);
    }

    private static <T extends PcPart> List<T> all(Map<String, PcPart> found, String field, List<String> ids,
                                                  Class<T> type) {
        List<T> list = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            T part = one(found, field + "[" + i + "]", field, ids.get(i), type);
            if (part != null) {
                list.add(part);
            }
        }
        return list;
    }

    private static void addIfAny(Map<String, List<PcPart>> used, String field, PcPart part) {
        if (part != null) {
            used.put(field, List.of(part));
        }
    }
}
