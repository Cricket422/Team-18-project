package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** How computers' upgrade notes are read: which CPUs fit a socket, and whether a part can be swapped at all. */
@UnitTest
class UpgradeRulesTest {

    private static final String LGA1151 = "Socketed: LGA1151 (Intel 8th–9th gen)";
    private static final String LGA1151_T = "Socketed: LGA1151 (Intel 8th–9th gen, 35 W T-series)";
    private static final String LGA1700 = "Socketed: LGA1700 (Intel 12th–14th gen)";

    @Test
    void socket_acceptsOnlyItsGenerations() {
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i7-8700 @ 3.20GHz", LGA1151)).isTrue();
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i9-9900K @ 3.60GHz", LGA1151)).isTrue();
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i5-10400 @ 2.90GHz", LGA1151)).isFalse();
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i7-6800K @ 3.40GHz", LGA1151)).isFalse();
    }

    @Test
    void socket_handlesFiveDigitModelNumbers() {
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i7-12700K", LGA1700)).isTrue();
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i9-14900K", LGA1700)).isTrue();
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i7-11700K", LGA1700)).isFalse();
    }

    @Test
    void socket_tSeriesOnlyWhenTheNoteSaysSo() {
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i5-8500T @ 2.10GHz", LGA1151_T)).isTrue();
        assertThat(UpgradeServiceImpl.fitsSocket("Intel Core i7-8700 @ 3.20GHz", LGA1151_T)).isFalse();
    }

    @Test
    void socket_nonIntelCoreChipsCantBeConfirmed() {
        assertThat(UpgradeServiceImpl.fitsSocket("AMD Ryzen 5 3600", LGA1151)).isFalse();
        assertThat(UpgradeServiceImpl.fitsSocket("AMD Ryzen 5 3600", "Socketed (details unknown)")).isTrue();
    }

    @Test
    void upgradePossible_readFromTheNotes() {
        assertThat(UpgradeServiceImpl.cpuUpgradePossible("Soldered (not upgradeable)")).isEqualTo("No");
        assertThat(UpgradeServiceImpl.cpuUpgradePossible(LGA1151)).isEqualTo("Possibly");
        assertThat(UpgradeServiceImpl.gpuUpgradePossible("Built in (not upgradeable)")).isEqualTo("No");
        assertThat(UpgradeServiceImpl.gpuUpgradePossible("Full-height PCIe x16 slot")).isEqualTo("Yes");
        assertThat(UpgradeServiceImpl.gpuUpgradePossible("Low-profile PCIe cards only")).isEqualTo("Possibly");
    }
}
