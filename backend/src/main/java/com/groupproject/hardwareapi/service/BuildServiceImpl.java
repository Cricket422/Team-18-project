package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.PcPartDao;
import com.groupproject.hardwareapi.dto.BuildCheck;
import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BuildServiceImpl implements BuildService {

    private final PcPartDao parts;

    public BuildServiceImpl(PcPartDao parts) {
        this.parts = parts;
    }

    @Override
    public BuildCheckResult check(BuildRequest build) {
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

        BuildChecks.Parts chosen = new BuildChecks.Parts(
                one(found, "cpu", build.cpu(), PcPart.Cpu.class),
                one(found, "motherboard", build.motherboard(), PcPart.Motherboard.class),
                all(found, "ram", build.ram(), PcPart.Ram.class),
                one(found, "gpu", build.gpu(), PcPart.Gpu.class),
                one(found, "psu", build.psu(), PcPart.Psu.class),
                one(found, "case", build.pcCase(), PcPart.Case.class),
                one(found, "cooler", build.cooler(), PcPart.Cooler.class),
                all(found, "storage", build.storage(), PcPart.Storage.class));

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

    private static <T extends PcPart> T one(Map<String, PcPart> found, String field, String id, Class<T> type) {
        return one(found, field, field, id, type);
    }

    private static <T extends PcPart> T one(Map<String, PcPart> found, String field, String kind, String id,
                                            Class<T> type) {
        if (id == null || id.isBlank()) {
            return null;
        }
        PcPart part = found.get(id.trim().toLowerCase());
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
