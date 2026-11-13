package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AmountCheck;
import com.groupproject.hardwareapi.dto.AppPartCheck;
import com.groupproject.hardwareapi.dto.BuildAppCheck;
import com.groupproject.hardwareapi.dto.BuildNeeds;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.model.PartRequirement;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static com.groupproject.hardwareapi.service.BuildChecksTest.board;
import static com.groupproject.hardwareapi.service.BuildChecksTest.cpu;
import static com.groupproject.hardwareapi.service.BuildChecksTest.ram;
import static org.assertj.core.api.Assertions.assertThat;

/** The rules behind suggested builds, with made-up apps and parts. The whole thing is in the endpoint tests. */
@UnitTest
class BuildRecommendationRulesTest {

    /** An app needing the given CPU and GPU scores, VRAM, RAM and storage (minimum, recommended). */
    static PartRequirement app(String name, Integer minCpu, Integer recCpu, Integer minGpu, Integer recGpu,
                               String minRam, String recRam, String minStorage, String recStorage) {
        return new PartRequirement(name, "Test", "Windows", "Native", null, null, null, null, minCpu, recCpu, null,
                null, null, null, null, null, null, minGpu, recGpu, null, null, null, null, null, null, null, null,
                null, dec(minRam), dec(recRam), dec(minStorage), dec(recStorage));
    }

    static BigDecimal dec(String s) {
        return s == null ? null : new BigDecimal(s);
    }

    // ------------------------------------------------------------------ needs

    @Test
    void needs_takeTheHighestOfEachApp_andAddUpStorage() {
        List<PartRequirement> apps = List.of(
                app("Game", 10000, 20000, 8000, 15000, "16", "32", "100", "150"),
                app("Editor", 12000, 15000, null, null, "8", null, "300", null));
        BuildNeeds rec = BuildRecommendationServiceImpl.needs(apps, true);
        assertThat(rec.cpuScore()).isEqualTo(20000);
        assertThat(rec.gpuScore()).isEqualTo(15000);
        assertThat(rec.ramGb()).isEqualByComparingTo("32");
        assertThat(rec.storageGb()).isEqualByComparingTo("514");          // 150 + 300 + 64 for the OS
        assertThat(rec.why()).contains("20000 CPU Mark: for Game", "32 GB of RAM: for Game");

        BuildNeeds min = BuildRecommendationServiceImpl.needs(apps, false);
        assertThat(min.cpuScore()).isEqualTo(12000);                       // Editor's minimum is higher than Game's
        assertThat(min.gpuScore()).isEqualTo(8000);
        assertThat(min.ramGb()).isEqualByComparingTo("16");
        assertThat(min.storageGb()).isEqualByComparingTo("464");           // 100 + 300 + 64
    }

    @Test
    void needs_haveSensibleFloors() {
        BuildNeeds light = BuildRecommendationServiceImpl.needs(
                List.of(app("Notes", null, null, null, null, "2", null, "1", null)), false);
        assertThat(light.cpuScore()).isNull();
        assertThat(light.gpuScore()).isNull();                             // no graphics card needed
        assertThat(light.ramGb()).isEqualByComparingTo("8");
        assertThat(light.storageGb()).isEqualByComparingTo("256");
        assertThat(light.why()).contains("8 GB of RAM: our default for a usable PC (the apps ask for 2 GB)");
        assertThat(BuildRecommendationServiceImpl.needs(List.of(), true).ramGb()).isEqualByComparingTo("16");
        assertThat(BuildRecommendationServiceImpl.needs(List.of(), true).storageGb()).isEqualByComparingTo("512");
    }

    // ------------------------------------------------------------------ picking parts

    @Test
    void pick_takesTheFirstThatFits_inOrderOfPreference() {
        var build = new BuildChecks.Parts(cpu(), null, List.of(), null, null, null, null, List.of());
        PcPart.Motherboard intel = board("LGA 1700", "Intel B760", "Micro ATX", "DDR5", 4, 192, 4);
        PcPart.Motherboard am5 = board();
        assertThat(BuildRecommendationServiceImpl.pick(build, "motherboard", List.of(intel, am5))).isSameAs(am5);
    }

    @Test
    void pick_settlesForNotesOnlyWhenNothingFitsCleanly() {
        var build = new BuildChecks.Parts(cpu("AM5", "Zen 5", "Granite Ridge", 120, "x"), null, List.of(), null, null,
                null, null, List.of());
        PcPart.Motherboard needsBios = board();                           // 600-series board: BIOS update first
        PcPart.Motherboard b850 = board("AM5", "AMD B850", "ATX", "DDR5", 4, 192, 4);
        assertThat(BuildRecommendationServiceImpl.pick(build, "motherboard", List.of(needsBios, b850))).isSameAs(b850);
        assertThat(BuildRecommendationServiceImpl.pick(build, "motherboard", List.of(needsBios))).isSameAs(needsBios);
    }

    @Test
    void pick_neverReturnsOneThatWontWork() {
        var build = new BuildChecks.Parts(cpu(), board(), List.of(), null, null, null, null, List.of());
        assertThat(BuildRecommendationServiceImpl.pick(build, "ram", List.of(ram("DDR4", 2, 16)))).isNull();
    }

    // ------------------------------------------------------------------ did the build reach the target?

    static AppPartCheck part(String verdict, Integer recScore) {
        return new AppPartCheck("A", "Test", "Windows", verdict, null, null, null, recScore, null, null, null,
                List.of(), List.of(), List.of());
    }

    static BuildAppCheck result(String cpu, Integer cpuRec, String ram, BigDecimal ramRec) {
        return new BuildAppCheck("A", "Test", "x", part(cpu, cpuRec), part(PartChecks.NO_REQUIREMENT, null),
                new AmountCheck(ram, null, null, ramRec), new AmountCheck(PartChecks.NO_REQUIREMENT, null, null, null),
                List.of(), List.of(), List.of());
    }

    @Test
    void reachesTarget() {
        assertThat(BuildRecommendationServiceImpl.reachesTarget(
                result(PartChecks.MEETS_RECOMMENDED, 100, PartChecks.MEETS_RECOMMENDED, BigDecimal.ONE), true)).isTrue();
        assertThat(BuildRecommendationServiceImpl.reachesTarget(
                result(PartChecks.MEETS_MINIMUM, 100, PartChecks.MEETS_RECOMMENDED, BigDecimal.ONE), true)).isFalse();
        // nothing recommended to meet: the minimum is the most it can do
        assertThat(BuildRecommendationServiceImpl.reachesTarget(
                result(PartChecks.MEETS_MINIMUM, null, PartChecks.MEETS_MINIMUM, null), true)).isTrue();
        assertThat(BuildRecommendationServiceImpl.reachesTarget(
                result(PartChecks.MEETS_MINIMUM, 100, PartChecks.MEETS_MINIMUM, BigDecimal.ONE), false)).isTrue();
        assertThat(BuildRecommendationServiceImpl.reachesTarget(
                result(PartChecks.CANT_TELL, null, PartChecks.MEETS_MINIMUM, null), false)).isFalse();
    }
}
