package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildAppCheck;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.model.PartRequirement;
import com.groupproject.hardwareapi.service.BuildSoftwareChecks.Graphics;
import com.groupproject.hardwareapi.service.BuildSoftwareChecks.GraphicsKind;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.groupproject.hardwareapi.service.PartChecks.BELOW_MINIMUM;
import static com.groupproject.hardwareapi.service.PartChecks.CANT_TELL;
import static com.groupproject.hardwareapi.service.PartChecks.MEETS_MINIMUM;
import static com.groupproject.hardwareapi.service.PartChecks.MEETS_RECOMMENDED;
import static com.groupproject.hardwareapi.service.PartChecks.NOT_AVAILABLE;
import static com.groupproject.hardwareapi.service.PartChecks.NO_REQUIREMENT;
import static org.assertj.core.api.Assertions.assertThat;

/** The build-level software rules, with made-up parts and requirements. The per-part rules are in PartChecksTest. */
@UnitTest
class BuildSoftwareChecksTest {

    static final ComponentSummary CPU = new ComponentSummary("cpu-x", "cpu", "Test CPU", "X", "Desktop", 20000, 8, 16,
            null, null);
    static final ComponentSummary CARD = new ComponentSummary("gpu-x", "gpu", "Test GPU", "X", "Discrete", 15000, null,
            null, new BigDecimal("8"), null);
    static final Graphics WITH_CARD = new Graphics(GraphicsKind.CARD, CARD, "Test GPU");
    static final BigDecimal GB16 = new BigDecimal("16"), GB1000 = new BigDecimal("1000");

    /** CPU 10000/15000, GPU 10000/20000 with 4/8 GB, RAM 8/16 GB, storage 50/100 GB. */
    static PartRequirement req(String availability, BigDecimal minRam, BigDecimal recRam) {
        return new PartRequirement("Test App", "Test", "Windows", availability, "a CPU", "a better CPU", "a GPU",
                "a better GPU", 10000, 15000, null, null, null, null, null, null, null, 10000, 20000,
                new BigDecimal("4"), new BigDecimal("8"), null, null, null, null, null, null, null, minRam, recRam,
                new BigDecimal("50"), new BigDecimal("100"));
    }

    static PartRequirement req() {
        return req("Native", new BigDecimal("8"), new BigDecimal("16"));
    }

    /** Asks for nothing of the GPU. */
    static PartRequirement noGraphicsNeeded() {
        return new PartRequirement("Text Editor", "Test", "Windows", "Native", null, null, null, null, 1000, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, new BigDecimal("4"), null, null, null);
    }

    // ------------------------------------------------------------------ the whole app

    @Test
    void worstPartDecides() {
        BuildAppCheck r = BuildSoftwareChecks.check(req(), CPU, WITH_CARD, GB16, GB1000);
        assertThat(r.cpu().verdict()).isEqualTo(MEETS_RECOMMENDED);
        assertThat(r.gpu().verdict()).isEqualTo(MEETS_MINIMUM);       // 15000 < 20000 recommended
        assertThat(r.ram().verdict()).isEqualTo(MEETS_RECOMMENDED);
        assertThat(r.storage().verdict()).isEqualTo(MEETS_RECOMMENDED);
        assertThat(r.verdict()).isEqualTo(MEETS_MINIMUM);
        assertThat(r.reasons()).isEmpty();
    }

    @Test
    void tooLittleRam_isBelowMinimum_saysWhy() {
        BuildAppCheck r = BuildSoftwareChecks.check(req(), CPU, WITH_CARD, new BigDecimal("4"), GB1000);
        assertThat(r.verdict()).isEqualTo(BELOW_MINIMUM);
        assertThat(r.reasons()).containsExactly("RAM: 4 GB in the build, needs 8 GB");
    }

    @Test
    void noRamOrDriveYet_cantTell() {
        BuildAppCheck r = BuildSoftwareChecks.check(req(), CPU, WITH_CARD, null, null);
        assertThat(r.verdict()).isEqualTo(CANT_TELL);
        assertThat(r.reasons()).containsExactly("RAM: the build has no RAM yet", "Storage: the build has no drive yet");
    }

    @Test
    void partReasonsSayWhichPart() {
        ComponentSummary slowCpu = new ComponentSummary("cpu-y", "cpu", "Slow", "X", "Desktop", 5000, 4, 4, null, null);
        BuildAppCheck r = BuildSoftwareChecks.check(req(), slowCpu, WITH_CARD, GB16, GB1000);
        assertThat(r.verdict()).isEqualTo(BELOW_MINIMUM);
        assertThat(r.reasons()).singleElement().asString().startsWith("CPU: CPU Mark 5000 is below the minimum of 10000");
    }

    @Test
    void notAvailable_appliesToEveryPart() {
        BuildAppCheck r = BuildSoftwareChecks.check(req("Not available", null, null), CPU, WITH_CARD, null, null);
        assertThat(r.verdict()).isEqualTo(NOT_AVAILABLE);
        assertThat(List.of(r.cpu().verdict(), r.gpu().verdict(), r.ram().verdict(), r.storage().verdict()))
                .containsOnly(NOT_AVAILABLE);
        assertThat(r.reasons()).isEmpty();
    }

    // ------------------------------------------------------------------ graphics without a card

    @Test
    void noGraphicsAtAll_isBelowMinimum_evenForAppsThatAskNothingOfTheGpu() {
        Graphics none = new Graphics(GraphicsKind.NONE, null, null);
        assertThat(BuildSoftwareChecks.check(req(), CPU, none, GB16, GB1000).gpu().verdict()).isEqualTo(BELOW_MINIMUM);
        BuildAppCheck r = BuildSoftwareChecks.check(noGraphicsNeeded(), CPU, none, GB16, GB1000);
        assertThat(r.verdict()).isEqualTo(BELOW_MINIMUM);
        assertThat(r.reasons()).containsExactly("Graphics: the build has no graphics card, and the CPU has no built-in graphics");
    }

    @Test
    void unscoredBuiltInGraphics_cantTell_unlessTheAppNeedsNone() {
        Graphics unscored = new Graphics(GraphicsKind.BUILT_IN_UNSCORED, null, "AMD Radeon Graphics");
        BuildAppCheck r = BuildSoftwareChecks.check(req(), CPU, unscored, GB16, GB1000);
        assertThat(r.verdict()).isEqualTo(CANT_TELL);
        assertThat(r.reasons()).containsExactly("Graphics: the CPU's built-in graphics (AMD Radeon Graphics) have no benchmark score");
        assertThat(BuildSoftwareChecks.check(noGraphicsNeeded(), CPU, unscored, GB16, GB1000).verdict())
                .isEqualTo(MEETS_MINIMUM);
    }

    @Test
    void scoredBuiltInGraphics_useTheIntegratedRules() {   // integrated = no dedicated video memory
        ComponentSummary uhd = new ComponentSummary("gpu-uhd", "gpu", "Intel UHD Graphics 630", "Intel", "Integrated",
                1224, null, null, null, null);
        BuildAppCheck r = BuildSoftwareChecks.check(req(), CPU, new Graphics(GraphicsKind.BUILT_IN, uhd, "UHD"), GB16,
                GB1000);
        assertThat(r.gpu().verdict()).isEqualTo(BELOW_MINIMUM);
        assertThat(r.reasons()).anyMatch(x -> x.startsWith("Graphics: needs 4 GB of dedicated video memory"));
    }

    // ------------------------------------------------------------------ RAM and storage amounts

    @Test
    void amounts() {
        List<String> reasons = new ArrayList<>();
        assertThat(BuildSoftwareChecks.amount("RAM", GB16, null, null, "none", reasons).verdict()).isEqualTo(NO_REQUIREMENT);
        assertThat(BuildSoftwareChecks.amount("RAM", GB16, new BigDecimal("8"), null, "none", reasons).verdict()).isEqualTo(MEETS_MINIMUM);
        assertThat(BuildSoftwareChecks.amount("RAM", GB16, new BigDecimal("8"), GB16, "none", reasons).verdict()).isEqualTo(MEETS_RECOMMENDED);
        assertThat(BuildSoftwareChecks.amount("RAM", GB16, null, new BigDecimal("32"), "none", reasons).verdict()).isEqualTo(NO_REQUIREMENT);
        assertThat(BuildSoftwareChecks.amount("RAM", GB16, null, new BigDecimal("8"), "none", reasons).verdict()).isEqualTo(MEETS_RECOMMENDED);
        assertThat(reasons).isEmpty();
        assertThat(BuildSoftwareChecks.amount("RAM", new BigDecimal("7.5"), new BigDecimal("8.0"), null, "none", reasons).verdict())
                .isEqualTo(BELOW_MINIMUM);
        assertThat(reasons).containsExactly("RAM: 7.5 GB in the build, needs 8 GB");
    }

    @Test
    void combine() {
        assertThat(BuildSoftwareChecks.combine(List.of(NO_REQUIREMENT, NO_REQUIREMENT))).isEqualTo(NO_REQUIREMENT);
        assertThat(BuildSoftwareChecks.combine(List.of(NO_REQUIREMENT, MEETS_RECOMMENDED))).isEqualTo(MEETS_RECOMMENDED);
        assertThat(BuildSoftwareChecks.combine(List.of(MEETS_RECOMMENDED, MEETS_MINIMUM))).isEqualTo(MEETS_MINIMUM);
        assertThat(BuildSoftwareChecks.combine(List.of(MEETS_MINIMUM, CANT_TELL))).isEqualTo(CANT_TELL);
        assertThat(BuildSoftwareChecks.combine(List.of(CANT_TELL, BELOW_MINIMUM))).isEqualTo(BELOW_MINIMUM);
    }
}
