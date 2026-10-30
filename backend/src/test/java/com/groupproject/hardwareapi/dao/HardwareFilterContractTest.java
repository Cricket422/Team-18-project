package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.ComputerFeatures;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The hardware search's storage, screen, battery, port and wireless filters, and the specs that come back.
 * Subclasses supply the DAO, so the in-memory and SQL versions must agree. Results are newest first, as in
 * CatalogueDaoContractTest; with no filters that order is C046, C007, C022, C042, C061, C048, C063.
 * <p>
 * Sample specs used below (from computer_feature):
 * <pre>
 *        screen  battery  USB-C(TB) USB-A HDMI DP Eth SD  Wi-Fi     BT    storage
 *   C046  13.6    53.8      2 (2)     0     0    0   0   0  Wi-Fi 7   6.0   512 SSD
 *   C007  16.0    90.0      2 (1)     3     1    0   1   0  Wi-Fi 7   5.4  1000 SSD
 *   C022  18.0    97.0      3 (2)     3     1    1   1   1  Wi-Fi 7   5.4  2000 NVMe SSD
 *   C042  14.2    72.4      3 (3)     0     1    0   0   1  Wi-Fi 6E  5.3   512 NVMe SSD
 *   C061  13.4    55.0      2 (2)     0     0    0   0   0  Wi-Fi 7   5.4   512 SSD
 *   C048  14.0    68.0      1 (0)     3     1    0   1   1  Wi-Fi 5   4.2   256 SSD
 *   C063  desktop: no screen/battery/Wi-Fi/Bluetooth; 1 USB-C, 10 USB-A, 2 DisplayPort, Ethernet; 256 SSD
 * </pre>
 */
abstract class HardwareFilterContractTest {

    protected abstract CatalogueDao dao();

    private List<String> search(HardwareSearchRequest criteria) {
        return dao().searchComputers(criteria, 50).stream().map(ComputerSummary::computerId).toList();
    }

    /** A request with only the new filters set. */
    private static HardwareSearchRequest filters(BigDecimal minStorageGb, List<String> storageTypes,
                                                 BigDecimal minDisplayIn, BigDecimal maxDisplayIn,
                                                 BigDecimal minBatteryWh, List<String> ports, String minWifi,
                                                 BigDecimal minBluetooth) {
        return new HardwareSearchRequest(null, null, null, null, minStorageGb, storageTypes, minDisplayIn, maxDisplayIn,
                minBatteryWh, ports, minWifi, minBluetooth, null);
    }

    private static BigDecimal n(String value) {
        return new BigDecimal(value);
    }

    // ------------------------------------------------------------------ storage

    @Test
    void minStorage() {
        assertThat(search(filters(n("1000"), null, null, null, null, null, null, null))).containsExactly("C007", "C022");
    }

    @Test
    void storageTypes_matchAnyOfThem() {
        assertThat(search(filters(null, List.of("NVMe SSD"), null, null, null, null, null, null)))
                .containsExactly("C022", "C042");
        assertThat(search(filters(null, List.of("NVMe SSD", "SSD"), null, null, null, null, null, null))).hasSize(7);
    }

    // ------------------------------------------------------------------ screen and battery

    @Test
    void screenSizeRange_includesBothEnds() {
        assertThat(search(filters(null, null, n("13.4"), n("14.0"), null, null, null, null)))
                .containsExactly("C046", "C061", "C048");
    }

    @Test
    void screenFilter_leavesOutDesktopsWithoutAScreen() {
        assertThat(search(filters(null, null, n("1"), null, null, null, null, null)))
                .containsExactly("C046", "C007", "C022", "C042", "C061", "C048");
    }

    @Test
    void minBattery() {
        assertThat(search(filters(null, null, null, null, n("70"), null, null, null)))
                .containsExactly("C007", "C022", "C042");
    }

    // ------------------------------------------------------------------ ports

    @Test
    void ports_oneMustHave() {
        assertThat(search(filters(null, null, null, null, null, List.of("ethernet"), null, null)))
                .containsExactly("C007", "C022", "C048", "C063");
        assertThat(search(filters(null, null, null, null, null, List.of("displayport"), null, null)))
                .containsExactly("C022", "C063");
    }

    @Test
    void ports_everyOneListedMustBeThere() {
        assertThat(search(filters(null, null, null, null, null, List.of("thunderbolt", "hdmi"), null, null)))
                .containsExactly("C007", "C022", "C042");
        assertThat(search(filters(null, null, null, null, null, List.of("thunderbolt", "hdmi", "sd-card"), null, null)))
                .containsExactly("C022", "C042");
    }

    // ------------------------------------------------------------------ wireless

    @Test
    void wifi_atLeast() {
        assertThat(search(filters(null, null, null, null, null, null, "Wi-Fi 7", null)))
                .containsExactly("C046", "C007", "C022", "C061");
        // Wi-Fi 6E counts as newer than Wi-Fi 6; the Wi-Fi 5 laptop and the desktop without Wi-Fi drop out
        assertThat(search(filters(null, null, null, null, null, null, "Wi-Fi 6", null)))
                .containsExactly("C046", "C007", "C022", "C042", "C061");
    }

    @Test
    void bluetooth_atLeast() {
        assertThat(search(filters(null, null, null, null, null, null, null, n("5.4"))))
                .containsExactly("C046", "C007", "C022", "C061");
    }

    // ------------------------------------------------------------------ combined with the original filters

    @Test
    void newAndOriginalFilters_combine() {
        var criteria = new HardwareSearchRequest(null, List.of("Windows"), List.of("laptop"), n("16"), null, null, null,
                null, null, List.of("usb-a"), "Wi-Fi 6E", null, null);
        assertThat(search(criteria)).containsExactly("C007", "C022");
    }

    @Test
    void noNewFilters_givesTheSameResultsAsBefore() {
        assertThat(search(filters(null, null, null, null, null, null, null, null)))
                .containsExactly("C046", "C007", "C022", "C042", "C061", "C048", "C063");
    }

    // ------------------------------------------------------------------ what comes back

    @Test
    void results_includeStorageAndFeatures() {
        ComputerSummary c022 = dao().searchComputers(filters(n("2000"), null, null, null, null, null, null, null), 5).get(0);
        assertThat(c022.storageGb()).isEqualByComparingTo("2000");
        assertThat(c022.storageType()).isEqualTo("NVMe SSD");
        ComputerFeatures f = c022.features();
        assertThat(f.displayIn()).isEqualByComparingTo("18.0");
        assertThat(f.batteryWh()).isEqualByComparingTo("97.0");
        assertThat(f.ports()).isEqualTo(new ComputerFeatures.Ports(3, 2, 3, 1, 1, 1, 1, 1));
        assertThat(f.wifi()).isEqualTo("Wi-Fi 7");
        assertThat(f.bluetooth()).isEqualByComparingTo("5.4");
        assertThat(f.confidence()).isEqualTo("medium");
    }

    @Test
    void findComputer_desktopWithoutScreenOrWireless() {
        ComputerSummary pc = dao().findComputer("C063").orElseThrow();
        assertThat(pc.model()).isEqualTo("EliteDesk 800 G4 SFF (i5-8500, 8 GB, 256 GB)");
        assertThat(pc.storageGb()).isEqualByComparingTo("256");
        ComputerFeatures f = pc.features();
        assertThat(f.displayIn()).isNull();
        assertThat(f.batteryWh()).isNull();
        assertThat(f.batteryClaimedHours()).isNull();
        assertThat(f.wifi()).isNull();
        assertThat(f.bluetooth()).isNull();
        assertThat(f.ports()).isEqualTo(new ComputerFeatures.Ports(1, 0, 10, 0, 2, 1, 0, 3));
    }

    @Test
    void findComputer_includesRetired_andUnknownIsEmpty() {
        assertThat(dao().findComputer("C065")).isPresent();
        assertThat(dao().findComputer("C999")).isEmpty();
    }
}
