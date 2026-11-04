package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dto.BuildAppCheck;
import com.groupproject.hardwareapi.dto.BuildSoftwareCheck;
import com.groupproject.hardwareapi.dto.BuildSoftwareRequest;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.model.PartRequirement;
import com.groupproject.hardwareapi.service.BuildSoftwareChecks.Graphics;
import com.groupproject.hardwareapi.service.BuildSoftwareChecks.GraphicsKind;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class BuildSoftwareServiceImpl implements BuildSoftwareService {

    private final BuildService buildService;
    private final ComponentDao componentDao;
    private final CatalogueDao catalogueDao;

    public BuildSoftwareServiceImpl(BuildService buildService, ComponentDao componentDao, CatalogueDao catalogueDao) {
        this.buildService = buildService;
        this.componentDao = componentDao;
        this.catalogueDao = catalogueDao;
    }

    @Override
    public BuildSoftwareCheck check(BuildSoftwareRequest request) {
        if (request.cpu() == null || request.cpu().isBlank()) {
            throw new InvalidFieldException("cpu", "choose a CPU to see what the build can run");
        }
        BuildChecks.Parts parts = buildService.lookUp(request.build());
        List<String> apps = AppNames.clean(catalogueDao, request.apps());

        ComponentSummary cpu = benchmark(parts.cpu().componentId());
        Graphics graphics = graphics(parts.cpu(), cpu, parts.gpu());
        BigDecimal ramGb = parts.ram().isEmpty() ? null
                : parts.ram().stream().map(PcPart.Ram::capacityGb).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal storageGb = parts.storage().isEmpty() ? null
                : BigDecimal.valueOf(parts.storage().stream().mapToLong(PcPart.Storage::capacityGb).sum());

        List<PartRequirement> requirements = componentDao.findPartRequirements(request.os(), apps);
        List<BuildAppCheck> results = requirements.stream()
                .map(r -> BuildSoftwareChecks.check(r, cpu, graphics, ramGb, storageGb))
                .toList();
        return new BuildSoftwareCheck(request.os(), BuildChecks.verdict(BuildChecks.run(parts)), graphics.name(),
                summarise(results), notes(graphics, requirements, storageGb), results);
    }

    private ComponentSummary benchmark(String componentId) {
        return componentDao.findComponent(componentId)
                .orElseThrow(() -> new IllegalStateException("PC part linked to unknown component " + componentId));
    }

    private Graphics graphics(PcPart.Cpu cpuPart, ComponentSummary cpu, PcPart.Gpu gpu) {
        return graphics(componentDao, cpuPart, cpu, gpu == null ? null : benchmark(gpu.componentId()), gpu);
    }

    /** The card if there is one; otherwise the CPU's built-in graphics, benchmarked when the catalogue has them. */
    static Graphics graphics(ComponentDao componentDao, PcPart.Cpu cpuPart, ComponentSummary cpu,
                             ComponentSummary gpuBenchmark, PcPart.Gpu gpu) {
        if (gpu != null) {
            return new Graphics(GraphicsKind.CARD, gpuBenchmark, gpu.name());
        }
        if (cpuPart.integratedGraphics() == null) {
            return new Graphics(GraphicsKind.NONE, null, null);
        }
        if (cpu.integratedGpu() != null) {
            List<String> words = Arrays.asList(cpu.integratedGpu().toLowerCase(Locale.ROOT).split("\\s+"));
            for (ComponentSummary g : componentDao.searchComponents("gpu", words, 20)) {
                if (g.name().equals(cpu.integratedGpu())) {
                    return new Graphics(GraphicsKind.BUILT_IN, g, g.name() + " (built into the CPU)");
                }
            }
        }
        return new Graphics(GraphicsKind.BUILT_IN_UNSCORED, null, cpuPart.integratedGraphics());
    }

    private static List<String> notes(Graphics graphics, List<PartRequirement> requirements, BigDecimal storageGb) {
        List<String> notes = new ArrayList<>();
        switch (graphics.kind()) {
            case BUILT_IN -> notes.add("There's no graphics card, so the graphics checks use the CPU's built-in "
                    + graphics.benchmark().name() + ".");
            case BUILT_IN_UNSCORED -> notes.add("There's no graphics card, and the CPU's built-in graphics ("
                    + graphics.name() + ") have no benchmark score, so apps that need graphics show Can't tell.");
            case NONE -> notes.add("There's no graphics card and the CPU has no built-in graphics, so this PC "
                    + "can't show a picture. Add a graphics card.");
            default -> { }
        }
        List<BigDecimal> storage = requirements.stream()
                .filter(r -> r.availability() == null || "Native".equals(r.availability()))
                .map(PartRequirement::minStorageGb).filter(java.util.Objects::nonNull).toList();
        if (storage.size() > 1) {
            BigDecimal total = storage.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            notes.add("Storage is checked one app at a time. Installed together, these apps need at least "
                    + BuildSoftwareChecks.gb(total) + ", plus room for the operating system"
                    + (storageGb == null ? "." : "; the build has " + BuildSoftwareChecks.gb(storageGb) + "."));
        }
        return List.copyOf(notes);
    }

    private static Map<String, Integer> summarise(List<BuildAppCheck> results) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String verdict : PartChecks.VERDICT_ORDER) {
            int n = (int) results.stream().filter(r -> r.verdict().equals(verdict)).count();
            if (n > 0) counts.put(verdict, n);
        }
        return counts;
    }
}
