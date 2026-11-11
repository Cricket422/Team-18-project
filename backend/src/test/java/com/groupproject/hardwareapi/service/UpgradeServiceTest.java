package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.dto.PartUpgrade;
import com.groupproject.hardwareapi.dto.UpgradeAdvice;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.ComputerParts;
import com.groupproject.hardwareapi.model.PartRequirement;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Upgrade advice for a computer in the catalogue (GET /api/computers/{id}/upgrades), with made-up computers and
 * requirements, so each rule can be tested on its own: when an upgrade is needed, whether one is possible, and which
 * parts are suggested. The two DAOs are replaced by Mockito mocks; ComponentEndpointsTest covers the real data.
 */
@UnitTest
class UpgradeServiceTest {

    private ComponentDao components;
    private CatalogueDao catalogue;
    private UpgradeService service;

    private static final String SOCKETED = "Socketed: LGA1151 (Intel 8th–9th gen)";
    private static final String FULL_HEIGHT = "Full-height PCIe x16 slot";

    @BeforeEach
    void setUp() {
        components = mock(ComponentDao.class);
        catalogue = mock(CatalogueDao.class);
        service = new UpgradeServiceImpl(components, catalogue);
        when(catalogue.findCompatibility(any(), any())).thenReturn(Optional.empty());
        when(components.findUpgradeCandidates(any(), anyList(), anyInt(), any(), any())).thenReturn(List.of());
    }

    // ------------------------------------------------------------ made-up computers and requirements

    /** A desktop with an Intel i5-8500 (CPU Mark 9500, 6 cores) and a GTX 1050 (G3D 4500, 2 GB). */
    private static ComputerParts desktop(String cpuName, Integer cpuMark, BigDecimal vram, Integer g3d,
                                         String cpuUpgrade, String gpuUpgrade) {
        return new ComputerParts("C900", "Dell", "OptiPlex 3070", "desktop", "Windows", cpuName, 6, cpuMark,
                "GeForce GTX 1050", vram == null ? "Integrated" : "Discrete", vram, g3d, cpuUpgrade, gpuUpgrade);
    }

    private static ComputerParts officePc() {
        return desktop("Intel Core i5-8500", 9500, new BigDecimal("2"), 4500, SOCKETED, FULL_HEIGHT);
    }

    private void have(ComputerParts pc) {
        when(components.findComputerParts(pc.computerId())).thenReturn(Optional.of(pc));
    }

    /** Requirements for one app: CPU Mark, cores, G3D Mark and video memory at minimum and recommended. */
    private void needs(String availability, Integer minCpu, Integer recCpu, Integer cores, Integer minGpu,
                       Integer recGpu, BigDecimal minVram, BigDecimal recVram, Boolean minShared, Boolean recShared,
                       Boolean certified) {
        PartRequirement r = new PartRequirement("TestApp", "Games", "Windows", availability,
                "a min CPU", "a rec CPU", "a min GPU", "a rec GPU", minCpu, recCpu, cores, null,
                null, null, null, null, null, minGpu, recGpu, minVram, recVram, minShared, recShared,
                null, null, null, null, certified, null, null, null, null);
        when(components.findPartRequirements(eq("Windows"), eq(List.of("TestApp")))).thenReturn(List.of(r));
    }

    private UpgradeAdvice advise(String target) {
        return service.advise("C900", "  TestApp ", target, 5);
    }

    private static PartUpgrade part(UpgradeAdvice a, String component) {
        return a.parts().stream().filter(p -> p.component().equals(component)).findFirst().orElseThrow();
    }

    private static ComponentSummary cpu(String name, int score, Integer cores) {
        return new ComponentSummary(name, "cpu", name, "Intel", "Desktop", score, cores, cores, null, null);
    }

    // ------------------------------------------------------------ when no upgrade helps or is needed

    @Test
    void anAppForAnotherOs_orInTheBrowser_needsNoParts() {
        have(officePc());
        needs("Not available", 5000, null, null, null, null, null, null, null, null, null);
        assertThat(advise("minimum").message()).isEqualTo("TestApp has no version for Windows, so upgrading parts won't help.");
        needs("Browser", 5000, null, null, null, null, null, null, null, null, null);
        UpgradeAdvice browser = advise("minimum");
        assertThat(browser.message()).isEqualTo("TestApp runs in the web browser on Windows, so no part upgrade is needed.");
        assertThat(browser.parts()).isEmpty();
    }

    @Test
    void aComputerThatsEnough_needsNothing() {
        have(officePc());
        needs("Native", 5000, 9000, 4, 3000, 4000, new BigDecimal("2"), new BigDecimal("2"), null, null, null);
        UpgradeAdvice a = advise("recommended");
        assertThat(a.parts()).extracting(PartUpgrade::needsUpgrade).containsExactly(false, false);
        assertThat(a.parts()).extracting(PartUpgrade::upgradePossible).containsOnly(UpgradeServiceImpl.NOT_NEEDED);
        assertThat(part(a, "cpu").requirement()).isEqualTo("a rec CPU");
        verify(components, never()).findUpgradeCandidates(any(), anyList(), anyInt(), any(), any());
    }

    @Test
    void theRecommendedTarget_fallsBackToTheMinimum_whenThereIsNoRecommendedFigure() {
        have(officePc());
        needs("Native", 12000, null, null, 6000, null, null, null, null, null, null);
        UpgradeAdvice a = advise("recommended");
        assertThat(part(a, "cpu").requiredScore()).isEqualTo(12000);
        assertThat(part(a, "gpu").requiredScore()).isEqualTo(6000);
    }

    @Test
    void otherIssuesFromTheCompatibilityCheck_areKept_butNotCpuOrGpuOnes() {
        have(officePc());
        needs("Native", 5000, null, null, null, null, null, null, null, null, null);
        CompatibilityIssue ram = new CompatibilityIssue("below_min", "ram", "too little RAM", "16 GB", "8 GB", "Yes", null);
        CompatibilityIssue cpuIssue = new CompatibilityIssue("below_min", "cpu", "slow", "x", "y", "No", null);
        when(catalogue.findCompatibility("C900", "TestApp"))
                .thenReturn(Optional.of(new CompatibilityResult("C900", "TestApp", "Below minimum", null, null,
                        List.of(ram, cpuIssue))));
        UpgradeAdvice a = advise("minimum");
        assertThat(a.currentVerdict()).isEqualTo("Below minimum");
        assertThat(a.otherIssues()).containsExactly(ram);
    }

    @Test
    void anUnknownComputerOrApp_is404() {
        assertThatThrownBy(() -> service.advise("C404", "TestApp", "minimum", 5)).isInstanceOf(NotFoundException.class);
        have(officePc());
        when(components.findPartRequirements(any(), anyList())).thenReturn(List.of());
        assertThatThrownBy(() -> advise("minimum")).isInstanceOf(NotFoundException.class)
                .hasMessageContaining("No app called 'TestApp'");
    }

    // ------------------------------------------------------------ CPU

    @Test
    void cpu_tooFewCores_isAnUpgradeEvenWhenTheScoreIsEnough() {
        have(officePc());
        needs("Native", 5000, null, 8, null, null, null, null, null, null, null);
        when(components.findUpgradeCandidates(eq("cpu"), eq(List.of("Desktop")), eq(9501), isNull(), eq("Intel")))
                .thenReturn(List.of(cpu("Intel Core i7-8700", 15000, 6), cpu("Intel Core i9-9900", 18000, 8),
                        cpu("Intel Core i7-12700K", 30000, 12)));
        PartUpgrade p = part(advise("minimum"), "cpu");
        assertThat(p.needsUpgrade()).isTrue();
        assertThat(p.upgradePossible()).isEqualTo(UpgradeServiceImpl.POSSIBLY);
        // the 6-core chip is too small, and the 12th-gen one doesn't fit an 8th–9th gen socket
        assertThat(p.suggestions()).extracting(ComponentSummary::name).containsExactly("Intel Core i9-9900");
    }

    @Test
    void cpu_neverSuggestsAChipSlowerThanTheOneFitted() {
        have(officePc());
        needs("Native", 5000, null, 8, null, null, null, null, null, null, null);
        advise("minimum");
        verify(components).findUpgradeCandidates(eq("cpu"), anyList(), eq(9501), isNull(), eq("Intel"));
    }

    @Test
    void cpu_amdChipsAreSearchedForAsAmd_andUnknownBrandsWithoutABrand() {
        have(desktop("AMD Ryzen 5 1600", 12000, new BigDecimal("2"), 4500, "Socketed: AM4", FULL_HEIGHT));
        needs("Native", 20000, null, null, null, null, null, null, null, null, null);
        advise("minimum");
        verify(components).findUpgradeCandidates(eq("cpu"), anyList(), eq(20000), isNull(), eq("AMD"));

        have(desktop("Zhaoxin KX-6000", null, new BigDecimal("2"), 4500, "Socketed: unknown", FULL_HEIGHT));
        advise("minimum");
        verify(components).findUpgradeCandidates(eq("cpu"), anyList(), eq(20000), isNull(), isNull());
    }

    @Test
    void cpu_aChipWithNoScore_countsAsTooSlow() {
        have(desktop("Intel Core i5-8500", null, new BigDecimal("2"), 4500, "Soldered (not upgradeable)", FULL_HEIGHT));
        needs("Native", 5000, null, null, null, null, null, null, null, null, null);
        PartUpgrade p = part(advise("minimum"), "cpu");
        assertThat(p.needsUpgrade()).isTrue();
        assertThat(p.upgradePossible()).isEqualTo(UpgradeServiceImpl.NO);
        assertThat(p.suggestions()).isEmpty();
    }

    @Test
    void cpu_laptopsGetNoSuggestions_evenWithASocket() {
        ComputerParts laptop = new ComputerParts("C900", "Dell", "Latitude", "laptop", "Windows", "Intel Core i5-8350U",
                4, 6000, "Intel UHD 620", "Integrated", null, 1000, SOCKETED, "Built in (not upgradeable)");
        have(laptop);
        needs("Native", 9000, null, null, null, null, null, null, null, null, null);
        PartUpgrade p = part(advise("minimum"), "cpu");
        assertThat(p.needsUpgrade()).isTrue();
        assertThat(p.suggestions()).isEmpty();
    }

    @Test
    void cpu_aNoteWithoutSocketedOrSoldered_isUnknown() {
        assertThat(UpgradeServiceImpl.cpuUpgradePossible(null)).isEqualTo("Unknown");
        assertThat(UpgradeServiceImpl.cpuUpgradePossible("Ask the manufacturer")).isEqualTo("Unknown");
        assertThat(UpgradeServiceImpl.cpuUpgradePossible("Socketed: AM4")).isEqualTo(UpgradeServiceImpl.POSSIBLY);
        assertThat(UpgradeServiceImpl.cpuUpgradePossible("Soldered BGA")).isEqualTo(UpgradeServiceImpl.NO);
    }

    // ------------------------------------------------------------ GPU

    @Test
    void gpu_tooLittleVideoMemory_isAnUpgrade_andTheCardsMustBeFaster() {
        have(officePc());                                         // 2 GB, G3D 4500
        needs("Native", null, null, null, 3000, null, new BigDecimal("4"), null, null, null, null);
        PartUpgrade p = part(advise("minimum"), "gpu");
        assertThat(p.needsUpgrade()).isTrue();
        assertThat(p.upgradePossible()).isEqualTo(UpgradeServiceImpl.YES);
        verify(components).findUpgradeCandidates("gpu", List.of("Discrete"), 4501, new BigDecimal("4"), null);
    }

    @Test
    void gpu_builtInGraphics_isEnoughOnlyIfSharedMemoryCounts() {
        ComputerParts integrated = desktop("Intel Core i5-8500", 9500, null, 1200, SOCKETED, "Low-profile PCIe cards only");
        have(integrated);
        needs("Native", null, null, null, 1000, null, new BigDecimal("2"), null, true, null, null);
        assertThat(part(advise("minimum"), "gpu").needsUpgrade()).isFalse();

        needs("Native", null, null, null, 1000, null, new BigDecimal("2"), null, false, null, null);
        PartUpgrade p = part(advise("minimum"), "gpu");
        assertThat(p.needsUpgrade()).isTrue();
        assertThat(p.upgradePossible()).isEqualTo(UpgradeServiceImpl.POSSIBLY);   // low-profile cards only
    }

    @Test
    void gpu_theRecommendedVideoMemoryAndItsSharedRule_areUsedForTheRecommendedTarget() {
        ComputerParts integrated = desktop("Intel Core i5-8500", 9500, null, 1200, SOCKETED, FULL_HEIGHT);
        have(integrated);
        // the minimum allows shared memory, the recommended level doesn't
        needs("Native", null, null, null, 1000, 1000, new BigDecimal("2"), new BigDecimal("4"), true, false, null);
        assertThat(part(advise("minimum"), "gpu").needsUpgrade()).isFalse();
        PartUpgrade rec = part(advise("recommended"), "gpu");
        assertThat(rec.needsUpgrade()).isTrue();
        assertThat(rec.requiredVramGb()).isEqualByComparingTo("4");
        assertThat(rec.requirement()).isEqualTo("a rec GPU");
    }

    @Test
    void gpu_certifiedApps_alsoGetWorkstationCards() {
        have(officePc());
        needs("Native", null, null, null, 8000, null, null, null, null, null, true);
        advise("minimum");
        verify(components).findUpgradeCandidates("gpu", List.of("Discrete", "Workstation"), 8000, null, null);
    }

    @Test
    void gpu_aCardWithNoScore_countsAsTooSlow_andBuiltInGraphicsCantBeUpgraded() {
        have(desktop("Intel Core i5-8500", 9500, null, null, SOCKETED, "Built in (not upgradeable)"));
        needs("Native", null, null, null, 1000, null, null, null, null, null, null);
        PartUpgrade p = part(advise("minimum"), "gpu");
        assertThat(p.needsUpgrade()).isTrue();
        assertThat(p.upgradePossible()).isEqualTo(UpgradeServiceImpl.NO);
        verify(components, never()).findUpgradeCandidates(eq("gpu"), anyList(), anyInt(), any(), any());
    }

    @Test
    void gpu_aMissingNote_isUnknown() {
        assertThat(UpgradeServiceImpl.gpuUpgradePossible(null)).isEqualTo("Unknown");
        assertThat(UpgradeServiceImpl.gpuUpgradePossible("Only with an optional riser kit"))
                .isEqualTo(UpgradeServiceImpl.POSSIBLY);
    }

    @Test
    void theLimit_capsTheSuggestions() {
        have(officePc());
        needs("Native", null, null, null, 6000, null, null, null, null, null, null);
        when(components.findUpgradeCandidates(eq("gpu"), anyList(), anyInt(), any(), any()))
                .thenReturn(List.of(gpu("A", 7000), gpu("B", 8000), gpu("C", 9000)));
        assertThat(part(service.advise("C900", "TestApp", "minimum", 2), "gpu").suggestions())
                .extracting(ComponentSummary::name).containsExactly("A", "B");
    }

    private static ComponentSummary gpu(String name, int score) {
        return new ComponentSummary(name, "gpu", name, "NVIDIA", "Discrete", score, null, null, new BigDecimal("8"), null);
    }
}
