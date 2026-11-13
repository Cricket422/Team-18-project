package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AppCheck;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The rules for taking a user's own RAM and storage upgrades into account (UpgradeAdjustments). */
@UnitTest
class UpgradeAdjustmentsTest {

    private static CompatibilityIssue fail(String component, String required) {
        return new CompatibilityIssue("fail", component, component + " too low", required, "less", "Yes", null);
    }

    private static CompatibilityResult failing(CompatibilityIssue... issues) {
        return new CompatibilityResult("C063", "App", "Fails minimum", "Below the minimum", "Yes", List.of(issues));
    }

    private static BigDecimal gb(String n) {
        return new BigDecimal(n);
    }

    @Test
    void enoughRam_fixesTheOnlyFailure_andTheAppMeetsTheMinimum() {
        AppCheck check = UpgradeAdjustments.apply(failing(fail("ram", "16 GB")), gb("16"), null);
        assertThat(check.verdict()).isEqualTo("Meets minimum");
        assertThat(check.stockVerdict()).isEqualTo("Fails minimum");
        assertThat(check.issues()).isEmpty();
        assertThat(check.fixedByUpgrades()).extracting(CompatibilityIssue::component).containsExactly("ram");
        assertThat(check.upgradePath()).isNull();
    }

    @Test
    void notEnoughRam_changesNothing() {
        AppCheck check = UpgradeAdjustments.apply(failing(fail("ram", "16 GB")), gb("12"), null);
        assertThat(check.verdict()).isEqualTo("Fails minimum");
        assertThat(check.fixedByUpgrades()).isEmpty();
        assertThat(check.issues()).hasSize(1);
    }

    @Test
    void otherFailuresRemain_soTheVerdictStays_butTheFixIsReported() {
        AppCheck check = UpgradeAdjustments.apply(
                failing(fail("ram", "16 GB"), fail("cpu", "CPU Mark 10689"), fail("gpu", "G3D Mark 9636")), gb("32"), null);
        assertThat(check.verdict()).isEqualTo("Fails minimum");
        assertThat(check.issues()).extracting(CompatibilityIssue::component).containsExactly("cpu", "gpu");
        assertThat(check.fixedByUpgrades()).extracting(CompatibilityIssue::component).containsExactly("ram");
    }

    @Test
    void storage_comparesDriveSizeWithSpaceRequired() {
        assertThat(UpgradeAdjustments.apply(failing(fail("storage", "150 GB free space")), null, gb("512")).verdict())
                .isEqualTo("Meets minimum");
        assertThat(UpgradeAdjustments.apply(failing(fail("storage", "150 GB free space")), null, gb("128")).verdict())
                .isEqualTo("Fails minimum");
    }

    @Test
    void anSsdRequirement_cantBeFixedBySize() {
        AppCheck check = UpgradeAdjustments.apply(failing(fail("storage", "SSD")), null, gb("2000"));
        assertThat(check.verdict()).isEqualTo("Fails minimum");
        assertThat(check.fixedByUpgrades()).isEmpty();
    }

    @Test
    void unknownIssues_areNeverTreatedAsFixed() {
        CompatibilityIssue unknown = new CompatibilityIssue("unknown", "ram", "can't tell", "16 GB", "?", null, null);
        AppCheck check = UpgradeAdjustments.apply(failing(unknown), gb("64"), null);
        assertThat(check.verdict()).isEqualTo("Fails minimum");
    }

    @Test
    void otherVerdicts_areLeftAlone() {
        CompatibilityResult meets = new CompatibilityResult("C063", "App", "Meets minimum", "ok", null, List.of());
        assertThat(UpgradeAdjustments.apply(meets, gb("64"), gb("2000")).verdict()).isEqualTo("Meets minimum");
        CompatibilityResult notOnOs = new CompatibilityResult("C063", "App", "Not available on this OS", "no", null, List.of());
        assertThat(UpgradeAdjustments.apply(notOnOs, gb("64"), null).verdict()).isEqualTo("Not available on this OS");
    }

    @Test
    void readsGigabytes() {
        assertThat(UpgradeAdjustments.gigabytes("16 GB")).isEqualByComparingTo("16");
        assertThat(UpgradeAdjustments.gigabytes("1.5 GB free space")).isEqualByComparingTo("1.5");
        assertThat(UpgradeAdjustments.gigabytes("SSD")).isNull();
        assertThat(UpgradeAdjustments.gigabytes(null)).isNull();
    }
}
