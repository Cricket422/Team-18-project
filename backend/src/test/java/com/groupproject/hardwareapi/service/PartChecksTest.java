package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AppPartCheck;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.PartRequirement;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** The part-only rules, one case each. Requirements are built by hand so each test shows exactly what it checks. */
@UnitTest
class PartChecksTest {

    private static final ComponentSummary I5_8500 = new ComponentSummary("cpu-i5-8500", "cpu",
            "Intel Core i5-8500 @ 3.00GHz", "Intel", "Desktop", 9500, 6, 6, null, "Intel UHD Graphics 630");
    private static final ComponentSummary M2 = new ComponentSummary("cpu-m2-8", "cpu",
            "Apple M2 8 Core 3500 MHz", "Apple", "Apple silicon", 15646, 8, 8, null, null);
    private static final ComponentSummary RTX_3060 = new ComponentSummary("gpu-rtx-3060", "gpu",
            "GeForce RTX 3060", "NVIDIA", "Discrete", 16886, null, null, new BigDecimal("12"), null);
    private static final ComponentSummary GTX_1050_TI = new ComponentSummary("gpu-gtx-1050-ti", "gpu",
            "GeForce GTX 1050 Ti", "NVIDIA", "Discrete", 6367, null, null, new BigDecimal("4"), null);
    private static final ComponentSummary UHD_630 = new ComponentSummary("gpu-uhd-630", "gpu",
            "Intel UHD Graphics 630", "Intel", "Integrated", 1224, null, null, null, null);

    /** A requirement with nothing set; each test fills in only what it's about. */
    private static Req req() {
        return new Req();
    }

    private static final class Req {
        String availability = "Native", minCpu, recCpu, minGpu, recGpu;
        Integer minCpuScore, recCpuScore, minCores, minGpuScore, recGpuScore;
        BigDecimal minGhz, minVram, recVram, directx, opengl;
        Boolean avx2, sse42, virt, apple, recApple, minShared, recShared, vulkan, metal, certified;

        PartRequirement build() {
            return new PartRequirement("Test App", "Test", "Windows", availability, minCpu, recCpu, minGpu, recGpu,
                    minCpuScore, recCpuScore, minCores, minGhz, avx2, sse42, virt, apple, recApple, minGpuScore,
                    recGpuScore, minVram, recVram, minShared, recShared, directx, opengl, vulkan, metal, certified,
                    null, null, null, null);
        }
    }

    // ------------------------------------------------------------------ CPU

    @Test
    void cpu_belowMinimumScore() {
        Req r = req(); r.minCpuScore = 10689; r.minCpu = "Intel Core i7-6800K";
        AppPartCheck c = PartChecks.check(I5_8500, r.build());
        assertThat(c.verdict()).isEqualTo(PartChecks.BELOW_MINIMUM);
        assertThat(c.reasons()).containsExactly("CPU Mark 9500 is below the minimum of 10689 (Intel Core i7-6800K)");
    }

    @Test
    void cpu_meetsMinimumButNotRecommended() {
        Req r = req(); r.minCpuScore = 2000; r.recCpuScore = 17416;
        assertThat(PartChecks.check(I5_8500, r.build()).verdict()).isEqualTo(PartChecks.MEETS_MINIMUM);
    }

    @Test
    void cpu_meetsRecommended() {
        Req r = req(); r.minCpuScore = 2000; r.recCpuScore = 9000;
        assertThat(PartChecks.check(I5_8500, r.build()).verdict()).isEqualTo(PartChecks.MEETS_RECOMMENDED);
    }

    @Test
    void cpu_tooFewCores() {
        Req r = req(); r.minCores = 8;
        AppPartCheck c = PartChecks.check(I5_8500, r.build());
        assertThat(c.verdict()).isEqualTo(PartChecks.BELOW_MINIMUM);
        assertThat(c.reasons()).containsExactly("needs 8 cores, this CPU has 6");
    }

    @Test
    void cpu_familyRuleCantBeScored() {
        Req r = req(); r.minCpu = "Intel Core i5 or Ryzen 5";
        AppPartCheck c = PartChecks.check(I5_8500, r.build());
        assertThat(c.verdict()).isEqualTo(PartChecks.CANT_TELL);
        assertThat(c.reasons()).hasSize(1);
    }

    @Test
    void cpu_basicTextRuleMeansNoSpecificRequirement() {
        Req r = req(); r.minCpu = "Intel Pentium 4 or newer with SSE3";
        assertThat(PartChecks.check(I5_8500, r.build()).verdict()).isEqualTo(PartChecks.NO_REQUIREMENT);
    }

    @Test
    void cpu_appleSiliconRequirement() {
        Req r = req(); r.apple = true;
        assertThat(PartChecks.check(I5_8500, r.build()).verdict()).isEqualTo(PartChecks.BELOW_MINIMUM);
        assertThat(PartChecks.check(M2, r.build()).verdict()).isEqualTo(PartChecks.MEETS_MINIMUM);
    }

    @Test
    void cpu_featuresAPartCantShowAreListedAsNotChecked() {
        Req r = req(); r.avx2 = true; r.virt = true; r.minGhz = new BigDecimal("1.60");
        assertThat(PartChecks.check(I5_8500, r.build()).notChecked())
                .containsExactly("AVX2 support", "hardware virtualisation", "clock speed (needs 1.6 GHz)");
    }

    @Test
    void appAvailabilityComesFirst() {
        Req browser = req(); browser.availability = "Browser"; browser.minCpuScore = 99999;
        Req missing = req(); missing.availability = "Not available";
        assertThat(PartChecks.check(I5_8500, browser.build()).verdict()).isEqualTo(PartChecks.RUNS_IN_BROWSER);
        assertThat(PartChecks.check(RTX_3060, missing.build()).verdict()).isEqualTo(PartChecks.NOT_AVAILABLE);
    }

    // ------------------------------------------------------------------ GPU

    @Test
    void gpu_belowMinimumScore() {
        Req r = req(); r.minGpuScore = 9636;
        AppPartCheck c = PartChecks.check(GTX_1050_TI, r.build());
        assertThat(c.verdict()).isEqualTo(PartChecks.BELOW_MINIMUM);
        assertThat(c.reasons()).containsExactly("G3D Mark 6367 is below the minimum of 9636");
    }

    @Test
    void gpu_integratedGraphicsFailDedicatedMemoryRule() {
        Req r = req(); r.minVram = new BigDecimal("4");
        AppPartCheck c = PartChecks.check(UHD_630, r.build());
        assertThat(c.verdict()).isEqualTo(PartChecks.BELOW_MINIMUM);
        assertThat(c.reasons().get(0)).contains("dedicated video memory");
    }

    @Test
    void gpu_integratedGraphicsPassWhenSharedMemoryCounts() {
        Req r = req(); r.minVram = new BigDecimal("2"); r.minShared = true;
        assertThat(PartChecks.check(UHD_630, r.build()).verdict()).isEqualTo(PartChecks.MEETS_MINIMUM);
    }

    @Test
    void gpu_tooLittleVideoMemory() {
        Req r = req(); r.minVram = new BigDecimal("6");
        assertThat(PartChecks.check(GTX_1050_TI, r.build()).reasons())
                .containsExactly("has 4 GB of video memory, needs 6 GB");
    }

    @Test
    void gpu_meetsRecommendedScoreAndMemory() {
        Req r = req(); r.minGpuScore = 9636; r.recGpuScore = 16026; r.minVram = new BigDecimal("4"); r.recVram = new BigDecimal("8");
        assertThat(PartChecks.check(RTX_3060, r.build()).verdict()).isEqualTo(PartChecks.MEETS_RECOMMENDED);
    }

    @Test
    void gpu_certifiedOnlyAppsNeverReachRecommended() {
        Req r = req(); r.minGpuScore = 1000; r.recGpuScore = 2000; r.certified = true;
        AppPartCheck c = PartChecks.check(RTX_3060, r.build());
        assertThat(c.verdict()).isEqualTo(PartChecks.MEETS_MINIMUM);
        assertThat(c.caveats()).containsExactly("the vendor only supports certified workstation GPUs");
    }

    @Test
    void gpu_apiLevelsAreNotChecked() {
        Req r = req(); r.directx = new BigDecimal("12"); r.opengl = new BigDecimal("4.3"); r.vulkan = true;
        AppPartCheck c = PartChecks.check(RTX_3060, r.build());
        assertThat(c.verdict()).isEqualTo(PartChecks.NO_REQUIREMENT);
        assertThat(c.notChecked()).containsExactly("DirectX 12", "OpenGL 4.3", "Vulkan 1.3");
    }
}
