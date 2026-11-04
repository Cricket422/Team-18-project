package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.ComputerParts;
import com.groupproject.hardwareapi.model.PartRequirement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks every {@link ComponentDao} method against sample-catalogue.json. Subclasses supply the DAO, so the
 * in-memory and SQL versions must agree. Expected values come from running SqlComponentDao's SQL on the sample
 * data in PostgreSQL. The sample has every CPU and GPU from the pipeline (501) and the 8 sample apps.
 */
abstract class ComponentDaoContractTest {

    protected abstract ComponentDao dao();

    private static List<String> ids(List<ComponentSummary> parts) {
        return parts.stream().map(ComponentSummary::componentId).toList();
    }

    // ------------------------------------------------------------------ search

    @Test
    void search_everyWordMustMatch_exactNameFirst() {
        assertThat(ids(dao().searchComponents(null, List.of("rtx", "3060"), 10)))
                .containsExactly("gpu-rtx-3060", "gpu-rtx-3060-ti", "gpu-rtx-3060-8gb", "gpu-rtx-3060-laptop");
    }

    @Test
    void search_findsCpusByModelNumber() {
        assertThat(ids(dao().searchComponents("cpu", List.of("i5-8500"), 10)))
                .containsExactly("cpu-i5-8500", "cpu-i5-8500t");
    }

    @Test
    void search_typeFilter() {
        assertThat(ids(dao().searchComponents("gpu", List.of("1060"), 10)))
                .containsExactly("gpu-gtx-1060", "gpu-gtx-1060-3gb", "gpu-gtx-1060-mobile");
        assertThat(dao().searchComponents("cpu", List.of("1060"), 10)).isEmpty();
    }

    @Test
    void search_shorterNamesFirst_andLimit() {
        assertThat(ids(dao().searchComponents(null, List.of("geforce"), 2))).containsExactly("gpu-6600", "gpu-mx350");
    }

    // ------------------------------------------------------------------ full list

    @Test
    void listComponents_everyPart_cpusFirst_thenBrand_thenName() {
        List<ComponentSummary> all = dao().listComponents(null);
        assertThat(all).hasSize(501);
        assertThat(ids(all).subList(0, 3)).containsExactly("cpu-a10-7850k", "cpu-a6-3650", "cpu-athlon-64-x2-dual-6000");
        assertThat(all.get(258).componentId()).isEqualTo("gpu-610m");          // first GPU, after the 258 CPUs
        assertThat(all.get(500).componentId()).isEqualTo("gpu-adreno-x1-85");          // the last one
        assertThat(all).isSortedAccordingTo(java.util.Comparator.comparing(ComponentSummary::componentType)
                .thenComparing(ComponentSummary::brand).thenComparing(ComponentSummary::name));
    }

    @Test
    void listComponents_byType() {
        assertThat(dao().listComponents("cpu")).hasSize(258).allSatisfy(c -> assertThat(c.componentType()).isEqualTo("cpu"));
        assertThat(dao().listComponents("gpu")).hasSize(243).allSatisfy(c -> assertThat(c.componentType()).isEqualTo("gpu"));
    }

    @Test
    void findComponent_returnsEveryField() {
        ComponentSummary gpu = dao().findComponent("gpu-rtx-3060").orElseThrow();
        assertThat(gpu.name()).isEqualTo("GeForce RTX 3060");
        assertThat(gpu.componentType()).isEqualTo("gpu");
        assertThat(gpu.segment()).isEqualTo("Discrete");
        assertThat(gpu.score()).isEqualTo(16886);
        assertThat(gpu.vramGb()).isEqualByComparingTo("12");

        ComponentSummary cpu = dao().findComponent("cpu-i5-8500").orElseThrow();
        assertThat(cpu.cores()).isEqualTo(6);
        assertThat(cpu.vramGb()).isNull();
        assertThat(cpu.integratedGpu()).isEqualTo("Intel UHD Graphics 630");

        assertThat(dao().findComponent("gpu-does-not-exist")).isEmpty();
    }

    // ------------------------------------------------------------------ requirements

    @Test
    void partRequirements_numbersAndFlags() {
        List<PartRequirement> reqs = dao().findPartRequirements("Windows",
                List.of("Microsoft Flight Simulator 2024", "Blender"));

        assertThat(reqs).extracting(PartRequirement::appName).containsExactly("Blender", "Microsoft Flight Simulator 2024");
        PartRequirement blender = reqs.get(0);
        assertThat(blender.minCpuCores()).isEqualTo(4);
        assertThat(blender.requiresSse42()).isTrue();
        assertThat(blender.requiresAvx2()).isNull();
        assertThat(blender.minVramGb()).isEqualByComparingTo("2");
        assertThat(blender.minVramSharedOk()).isTrue();
        assertThat(blender.minOpengl()).isEqualByComparingTo("4.3");

        PartRequirement flightSim = reqs.get(1);
        assertThat(flightSim.minCpuScore()).isEqualTo(10689);
        assertThat(flightSim.recCpuScore()).isEqualTo(17416);
        assertThat(flightSim.minGpuScore()).isEqualTo(9636);
        assertThat(flightSim.recGpuScore()).isEqualTo(16026);
        assertThat(flightSim.minVramGb()).isEqualByComparingTo("4");
        assertThat(flightSim.recVramGb()).isEqualByComparingTo("8");
        assertThat(flightSim.minGpuText()).isEqualTo("Radeon RX 5700 or GeForce GTX 970");
    }

    @Test
    void partRequirements_emptyListMeansEveryApp() {
        assertThat(dao().findPartRequirements("Windows", List.of())).extracting(PartRequirement::appName)
                .containsExactly("Adobe Photoshop", "Blender", "DaVinci Resolve", "Docker Desktop",
                        "Visual Studio Code", "Microsoft Flight Simulator 2024", "Steam", "Microsoft Word");
    }

    // ------------------------------------------------------------------ computers and upgrades

    @Test
    void computerParts() {
        ComputerParts pc = dao().findComputerParts("C063").orElseThrow();
        assertThat(pc.cpuMark()).isEqualTo(9500);
        assertThat(pc.gpuName()).isEqualTo("Intel UHD Graphics 630");
        assertThat(pc.vramGb()).isNull();
        assertThat(pc.g3dMark()).isEqualTo(1224);
        assertThat(pc.cpuUpgrade()).isEqualTo("Socketed: LGA1151 (Intel 8th–9th gen)");
        assertThat(pc.gpuUpgrade()).isEqualTo("Low-profile PCIe cards only");
        assertThat(dao().findComputerParts("C999")).isEmpty();
    }

    @Test
    void upgradeCandidates_gpus_leastPowerfulEnoughFirst() {
        List<ComponentSummary> gpus = dao().findUpgradeCandidates("gpu", List.of("Discrete"), 9636, new BigDecimal("4"), null);
        assertThat(ids(gpus).subList(0, 5))
                .containsExactly("gpu-gtx-970", "gpu-gtx-1060", "gpu-gtx-1650-super", "gpu-gtx-980", "gpu-gtx-1660");
        assertThat(gpus).allSatisfy(g -> {
            assertThat(g.score()).isGreaterThanOrEqualTo(9636);
            assertThat(g.vramGb()).isGreaterThanOrEqualTo(new BigDecimal("4"));
            assertThat(g.segment()).isEqualTo("Discrete");
        });
    }

    @Test
    void upgradeCandidates_cpus_byBrand() {
        List<ComponentSummary> cpus = dao().findUpgradeCandidates("cpu", List.of("Desktop"), 10689, null, "Intel");
        assertThat(ids(cpus).subList(0, 3)).containsExactly("cpu-i7-6800k", "cpu-i5-10400", "cpu-i5-10400f");
        assertThat(cpus).allSatisfy(c -> assertThat(c.brand()).isEqualTo("Intel"));
    }
}
