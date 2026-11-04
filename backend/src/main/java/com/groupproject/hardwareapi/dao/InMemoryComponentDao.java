package com.groupproject.hardwareapi.dao;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.ComputerParts;
import com.groupproject.hardwareapi.model.PartRequirement;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Serves CPUs/GPUs and part requirements from sample-catalogue.json, mirroring {@link SqlComponentDao} query by
 * query. Active with the "in-memory" profile; ComponentDaoContractTest checks both give the same answers.
 */
@Repository
@Profile("in-memory")
public class InMemoryComponentDao implements ComponentDao {

    record AppRow(int appId, String appName, String category, @JsonProperty("is_active") boolean active) { }

    record RequirementRow(int appId, String os, String availability, String minCpu, String recCpu, String minGpu,
                          String recGpu, BigDecimal minVramGb, BigDecimal recVramGb, BigDecimal minRamGb,
                          BigDecimal recRamGb, BigDecimal minStorageGb, BigDecimal recStorageGb) { }

    record PartRequirementRow(int appId, String os, Integer minCpuScore, Integer recCpuScore, Integer minCpuCores,
                              BigDecimal minCpuGhz, Boolean requiresAvx2, Boolean requiresSse42,
                              Boolean requiresVirtualisation, Boolean requiresAppleSilicon,
                              Boolean recRequiresAppleSilicon, Integer minGpuScore, Integer recGpuScore,
                              Boolean minVramSharedOk, Boolean recVramSharedOk, BigDecimal minDirectx,
                              BigDecimal minOpengl, @JsonProperty("requires_vulkan_1_3") Boolean requiresVulkan13,
                              Boolean requiresMetal, Boolean requiresCertifiedGpu) { }

    record ComponentRow(String componentId, String componentType, String name, String brand, String segment,
                        int score, Integer cores, Integer threads, BigDecimal vramGb, String integratedGpu,
                        String matchKey, String aliases, @JsonProperty("is_active") boolean active) {

        ComponentSummary summary() {
            return new ComponentSummary(componentId, componentType, name, brand, segment, score, cores, threads,
                    vramGb, integratedGpu);
        }

        String searchText() {
            return (name + " " + matchKey + " " + (aliases == null ? "" : aliases)).toLowerCase();
        }
    }

    record ComputerRow(String computerId, String brand, String model, String formFactor, String os, String cpuName,
                       Integer cpuCores, Integer cpuMark, String gpuName, String gpuType, BigDecimal vramGb,
                       Integer g3dMark, String cpuUpgrade, String gpuUpgrade) { }

    record SampleData(List<AppRow> application, List<RequirementRow> appRequirement,
                      List<PartRequirementRow> partRequirement, List<ComponentRow> component,
                      List<ComputerRow> computer) { }

    private final Map<Integer, AppRow> apps;
    private final List<RequirementRow> requirements;
    private final Map<String, PartRequirementRow> partRequirements;   // key: appId + "|" + os
    private final List<ComponentRow> components;
    private final List<ComputerRow> computers;

    public InMemoryComponentDao() {
        SampleData data = load("/sample-catalogue.json");
        apps = data.application().stream().collect(Collectors.toMap(AppRow::appId, Function.identity()));
        requirements = data.appRequirement();
        partRequirements = data.partRequirement().stream()
                .collect(Collectors.toMap(p -> p.appId() + "|" + p.os(), Function.identity()));
        components = data.component();
        computers = data.computer();
    }

    private static SampleData load(String resource) {
        ObjectMapper mapper = new ObjectMapper()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = InMemoryComponentDao.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + resource);
            }
            return mapper.readValue(in, SampleData.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't read " + resource, e);
        }
    }

    @Override
    public List<ComponentSummary> searchComponents(String type, List<String> words, int limit) {
        String phrase = String.join(" ", words);
        return components.stream()
                .filter(ComponentRow::active)
                .filter(c -> type == null || c.componentType().equals(type))
                .filter(c -> words.stream().allMatch(w -> c.searchText().contains(w)))
                .sorted(Comparator.comparing((ComponentRow c) -> !(c.matchKey().equals(phrase)
                                || c.name().toLowerCase().equals(phrase)))          // exact matches first
                        .thenComparingInt(c -> c.name().length())
                        .thenComparing(Comparator.comparingInt(ComponentRow::score).reversed())
                        .thenComparing(ComponentRow::componentId))
                .limit(limit)
                .map(ComponentRow::summary)
                .toList();
    }

    @Override
    public List<ComponentSummary> listComponents(String type) {
        return components.stream()
                .filter(ComponentRow::active)
                .filter(c -> type == null || c.componentType().equals(type))
                .sorted(Comparator.comparing(ComponentRow::componentType)
                        .thenComparing(ComponentRow::brand)
                        .thenComparing(ComponentRow::name)
                        .thenComparing(ComponentRow::componentId))
                .map(ComponentRow::summary)
                .toList();
    }

    @Override
    public Optional<ComponentSummary> findComponent(String componentId) {
        return components.stream().filter(c -> c.componentId().equals(componentId)).findFirst()
                .map(ComponentRow::summary);
    }

    @Override
    public List<PartRequirement> findPartRequirements(String os, List<String> appNames) {
        return requirements.stream()
                .filter(r -> r.os().equals(os))
                .filter(r -> apps.get(r.appId()).active())
                .filter(r -> appNames.isEmpty() || appNames.contains(apps.get(r.appId()).appName()))
                .map(r -> toPartRequirement(apps.get(r.appId()), r, partRequirements.get(r.appId() + "|" + r.os())))
                .sorted(Comparator.comparing(PartRequirement::category).thenComparing(PartRequirement::appName))
                .toList();
    }

    private static PartRequirement toPartRequirement(AppRow a, RequirementRow r, PartRequirementRow p) {
        PartRequirementRow q = p != null ? p : new PartRequirementRow(r.appId(), r.os(), null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
        return new PartRequirement(a.appName(), a.category(), r.os(), r.availability(), r.minCpu(), r.recCpu(),
                r.minGpu(), r.recGpu(), q.minCpuScore(), q.recCpuScore(), q.minCpuCores(), q.minCpuGhz(),
                q.requiresAvx2(), q.requiresSse42(), q.requiresVirtualisation(), q.requiresAppleSilicon(),
                q.recRequiresAppleSilicon(), q.minGpuScore(), q.recGpuScore(), r.minVramGb(), r.recVramGb(),
                q.minVramSharedOk(), q.recVramSharedOk(), q.minDirectx(), q.minOpengl(), q.requiresVulkan13(),
                q.requiresMetal(), q.requiresCertifiedGpu(), r.minRamGb(), r.recRamGb(), r.minStorageGb(),
                r.recStorageGb());
    }

    @Override
    public Optional<ComputerParts> findComputerParts(String computerId) {
        return computers.stream().filter(c -> c.computerId().equals(computerId)).findFirst()
                .map(c -> new ComputerParts(c.computerId(), c.brand(), c.model(), c.formFactor(), c.os(),
                        c.cpuName(), c.cpuCores(), c.cpuMark(), c.gpuName(), c.gpuType(), c.vramGb(), c.g3dMark(),
                        c.cpuUpgrade(), c.gpuUpgrade()));
    }

    @Override
    public List<ComponentSummary> findUpgradeCandidates(String type, List<String> segments, int minScore,
                                                        BigDecimal minVramGb, String brand) {
        return components.stream()
                .filter(ComponentRow::active)
                .filter(c -> c.componentType().equals(type) && segments.contains(c.segment()) && c.score() >= minScore)
                .filter(c -> minVramGb == null || (c.vramGb() != null && c.vramGb().compareTo(minVramGb) >= 0))
                .filter(c -> brand == null || c.brand().equals(brand))
                .sorted(Comparator.comparingInt(ComponentRow::score).thenComparing(ComponentRow::name))
                .map(ComponentRow::summary)
                .toList();
    }
}
