package com.groupproject.hardwareapi.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.groupproject.hardwareapi.dto.EntryIssue;
import com.groupproject.hardwareapi.dto.HardwareEntry;
import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rules an entry must pass before it can be approved, using the real parts from the sample catalogue.
 * Each test starts from a complete, valid laptop and breaks one thing.
 */
@SpringBootTest
@ActiveProfiles("in-memory")
@IntegrationTest
class HardwareEntryValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String VALID_LAPTOP = HardwareEntryFixtures.VALID_LAPTOP;

    @Autowired
    private HardwareEntryValidator validator;

    /** The valid laptop with one change made to its JSON. */
    private static HardwareEntry laptop(Consumer<ObjectNode> change) {
        try {
            ObjectNode node = (ObjectNode) JSON.readTree(VALID_LAPTOP);
            change.accept(node);
            return JSON.treeToValue(node, HardwareEntry.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private List<String> fields(HardwareEntry e) {
        return validator.check(e).stream().map(EntryIssue::field).toList();
    }

    @Test
    void aCompleteLaptop_hasNoIssues() {
        assertThat(validator.check(laptop(n -> { }))).isEmpty();
    }

    @Test
    void aDraftWithOnlyAModel_listsEverythingMissing() {
        List<String> fields = fields(new HardwareEntry(null, "Latitude 7490", null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null));
        assertThat(fields).contains("brand", "year", "formFactor", "os", "cpuComponentId", "boostGhz", "ramGb",
                "storageGb", "storageType", "source", "upgrades", "features");
    }

    @Test
    void modelsAlreadyInTheCatalogue_areRefused() {
        assertThat(fields(laptop(n -> n.put("model", "rog strix g16 g615 (i7-14650HX, RTX 5060 8 GB, 16 GB, 1 TB)"))))
                .containsExactly("model");
    }

    @Test
    void ranges_andCodes() {
        assertThat(fields(laptop(n -> n.put("year", 2003)))).containsExactly("year");
        assertThat(fields(laptop(n -> n.put("formFactor", "tablet")))).containsExactly("formFactor");
        assertThat(fields(laptop(n -> n.put("osVersionMax", 12)))).containsExactly("osVersionMax");
        assertThat(fields(laptop(n -> n.put("windowsEdition", "Ultimate")))).containsExactly("windowsEdition");
        assertThat(fields(laptop(n -> n.put("ramGb", 0)))).containsExactly("ramGb");
        assertThat(fields(laptop(n -> n.put("storageType", "Floppy")))).containsExactly("storageType");
        assertThat(fields(laptop(n -> n.put("source", "not a link")))).containsExactly("source");
        assertThat(fields(laptop(n -> n.put("source", "ftp://example.com/spec")))).containsExactly("source");
    }

    @Test
    void parts_mustExist_andFitTogether() {
        assertThat(fields(laptop(n -> n.put("cpuComponentId", "cpu-made-up")))).containsExactly("cpuComponentId");
        assertThat(fields(laptop(n -> n.put("cpuComponentId", "gpu-rtx-3060")))).containsExactly("cpuComponentId");
        // a CPU with no built-in graphics needs a GPU
        assertThat(fields(laptop(n -> n.put("cpuComponentId", "cpu-ryzen-5-1600")))).containsExactly("gpuComponentId");
        // with one, it's fine, but the GPU needs its memory size
        assertThat(fields(laptop(n -> n.put("cpuComponentId", "cpu-ryzen-5-1600").put("gpuComponentId", "gpu-rtx-3060"))))
                .containsExactly("vramGb");
        assertThat(validator.check(laptop(n -> n.put("cpuComponentId", "cpu-ryzen-5-1600")
                .put("gpuComponentId", "gpu-rtx-3060").put("vramGb", 12)))).isEmpty();
        // built-in graphics isn't a separate GPU
        assertThat(fields(laptop(n -> n.put("gpuComponentId", "gpu-610m").put("vramGb", 2)))).containsExactly("gpuComponentId");
        assertThat(fields(laptop(n -> n.put("vramGb", 4)))).containsExactly("vramGb");
    }

    @Test
    void appleAndSnapdragon_matchTheirOperatingSystems() {
        assertThat(fields(laptop(n -> n.put("cpuComponentId", "cpu-m4-10")))).contains("cpuComponentId");
        assertThat(fields(laptop(n -> n.put("brand", "Apple")))).contains("os");
        HardwareEntry mac = laptop(n -> {
            n.put("brand", "Apple").put("os", "macOS").put("osVersionMax", 27).put("cpuComponentId", "cpu-m4-10");
            n.remove("windowsEdition");
            n.remove("upgrades");                    // Apple silicon: the pipeline fills these in
        });
        assertThat(validator.check(mac)).isEmpty();
        assertThat(fields(laptop(n -> n.put("os", "macOS").put("osVersionMax", 15)))).contains("windowsEdition", "brand");
        HardwareEntry snapdragonMac = laptop(n -> {
            n.put("brand", "Apple").put("os", "macOS").put("osVersionMax", 27)
                    .put("cpuComponentId", "cpu-snapdragon-x1e80100");
            n.remove("windowsEdition");
        });
        assertThat(fields(snapdragonMac)).contains("cpuComponentId");
    }

    @Test
    void upgrades_suitTheFormFactor() {
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("gpu", "F")))).containsExactly("upgrades.gpu");
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("cpu", "AM4 (Ryzen 1000–5000)")))).containsExactly("upgrades.cpu");
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("ram", "4D")))).containsExactly("upgrades.ram");
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("ramMaxGb", 8)))).containsExactly("upgrades.ramMaxGb");
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("ram", "S")))).containsExactly("upgrades.ramMaxGb");
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("storage", "SD")))).containsExactly("upgrades.storage");
    }

    @Test
    void desktops_haveNoBattery_andMayHaveASocket() {
        HardwareEntry desktop = laptop(n -> {
            n.put("formFactor", "desktop").put("cpuComponentId", "cpu-ryzen-5-1600")
                    .put("gpuComponentId", "gpu-rtx-3060").put("vramGb", 12);
            n.withObject("/upgrades").put("ram", "4D").put("gpu", "F").put("cpu", "AM4 (Ryzen 1000–5000)");
            n.withObject("/features").putNull("displayIn").putNull("batteryWh").putNull("batteryClaimedHours").putNull("wifi");
        });
        assertThat(validator.check(desktop)).isEmpty();
        assertThat(fields(laptop(n -> n.put("formFactor", "desktop")))).contains("features.batteryWh");
    }

    @Test
    void features_screenBatteryPortsWireless() {
        assertThat(fields(laptop(n -> n.withObject("/features").putNull("displayIn")))).containsExactly("features.displayIn");
        assertThat(fields(laptop(n -> n.withObject("/features").putNull("batteryWh"))))
                .containsExactly("features.batteryWh", "features.batteryClaimedHours");
        assertThat(fields(laptop(n -> n.withObject("/features").putNull("wifi")))).containsExactly("features.wifi");
        assertThat(fields(laptop(n -> n.withObject("/features").put("wifi", "Wi-Fi 8")))).containsExactly("features.wifi");
        assertThat(fields(laptop(n -> n.withObject("/features/ports").put("thunderbolt", 2))))
                .containsExactly("features.ports.thunderbolt");
        assertThat(fields(laptop(n -> n.withObject("/features/ports").remove("hdmi"))))
                .containsExactly("features.ports.hdmi");
        assertThat(fields(laptop(n -> n.withObject("/features").putArray("sources")))).containsExactly("features.sources");
        assertThat(fields(laptop(n -> n.withObject("/features").put("confidence", "sure")))).containsExactly("features.confidence");
        assertThat(fields(laptop(n -> n.remove("features")))).containsExactly("features");
    }

    // ------------------------------------------------------------ each rule on its own (each one, when broken, is
    // reported against the right field and nothing else, so an admin knows exactly what to fix)

    @Test
    void identity_lengthsAndYears() {
        assertThat(fields(laptop(n -> n.put("model", "Abc")))).containsExactly("model");               // under 5
        assertThat(fields(laptop(n -> n.put("model", "x".repeat(151))))).containsExactly("model");
        assertThat(fields(laptop(n -> n.put("brand", "B".repeat(41))))).containsExactly("brand");
        assertThat(fields(laptop(n -> n.put("year", java.time.Year.now().getValue() + 2)))).containsExactly("year");
        assertThat(validator.check(laptop(n -> n.put("year", java.time.Year.now().getValue() + 1)))).isEmpty();
    }

    @Test
    void windows_needsItsHighestVersion() {
        assertThat(validator.check(laptop(n -> n.remove("osVersionMax"))))
                .extracting(EntryIssue::field, EntryIssue::message)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("osVersionMax", "is required"));
    }

    @Test
    void numbers_outsideTheirRange() {
        assertThat(fields(laptop(n -> n.put("boostGhz", 9)))).containsExactly("boostGhz");
        assertThat(fields(laptop(n -> n.put("storageGb", 8)))).containsExactly("storageGb");
        assertThat(fields(laptop(n -> n.withObject("/features").put("bluetooth", 3.0)))).containsExactly("features.bluetooth");
        assertThat(fields(laptop(n -> n.withObject("/features").put("batteryClaimedHours", 50))))
                .containsExactly("features.batteryClaimedHours");
    }

    @Test
    void links_mustBeHttpWithAHost() {
        assertThat(fields(laptop(n -> n.put("source", "https:///no-host")))).containsExactly("source");
        assertThat(fields(laptop(n -> n.put("source", "http://exa mple.com")))).containsExactly("source");   // can't parse
        assertThat(fields(laptop(n -> n.withObject("/features").putArray("sources").add("mailto:a@b.com"))))
                .containsExactly("features.sources");
        assertThat(validator.check(laptop(n -> n.put("source", "http://example.com/spec")))).isEmpty();
    }

    @Test
    void graphics_mustBeARealSeparateCard() {
        assertThat(fields(laptop(n -> n.put("gpuComponentId", "gpu-made-up").put("vramGb", 4))))
                .containsExactly("gpuComponentId");
        assertThat(fields(laptop(n -> n.put("gpuComponentId", "cpu-i5-8350u").put("vramGb", 4))))   // a CPU, not a GPU
                .containsExactly("gpuComponentId");
        assertThat(fields(laptop(n -> n.put("gpuComponentId", "gpu-rtx-3060").put("vramGb", 99))))
                .containsExactly("vramGb");
        HardwareEntry macWithACard = laptop(n -> {
            n.put("brand", "Apple").put("os", "macOS").put("osVersionMax", 27).put("cpuComponentId", "cpu-m4-10")
                    .put("gpuComponentId", "gpu-rtx-3060").put("vramGb", 12);
            n.remove("windowsEdition");
            n.remove("upgrades");
        });
        assertThat(validator.check(macWithACard)).extracting(EntryIssue::message)
                .containsExactly("must be left out: Apple silicon has its own graphics");
    }

    @Test
    void upgrades_cpuAndSolderedRam() {
        assertThat(fields(laptop(n -> n.withObject("/upgrades").remove("cpu")))).containsExactly("upgrades.cpu");
        HardwareEntry desktopWithAVagueSocket = laptop(n -> {
            n.put("formFactor", "desktop").put("cpuComponentId", "cpu-ryzen-5-1600")
                    .put("gpuComponentId", "gpu-rtx-3060").put("vramGb", 12);
            n.withObject("/upgrades").put("ram", "4D").put("gpu", "F").put("cpu", "AM");
            n.withObject("/features").putNull("displayIn").putNull("batteryWh").putNull("batteryClaimedHours").putNull("wifi");
        });
        assertThat(fields(desktopWithAVagueSocket)).containsExactly("upgrades.cpu");
        // soldered RAM: the maximum is what's fitted, or left out
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("ram", "S").put("ramMaxGb", 32))))
                .containsExactly("upgrades.ramMaxGb");
        assertThat(validator.check(laptop(n -> n.withObject("/upgrades").put("ram", "S").put("ramMaxGb", 16)))).isEmpty();
        assertThat(validator.check(laptop(n -> n.withObject("/upgrades").put("ram", "S").remove("ramMaxGb")))).isEmpty();
        assertThat(fields(laptop(n -> n.withObject("/upgrades").put("ramMaxGb", 2048)))).containsExactly("upgrades.ramMaxGb");
    }

    @Test
    void ports_presentAndSensible() {
        assertThat(fields(laptop(n -> n.withObject("/features").remove("ports")))).containsExactly("features.ports");
        assertThat(fields(laptop(n -> n.withObject("/features/ports").put("usbA", 21)))).containsExactly("features.ports.usbA");
        assertThat(fields(laptop(n -> n.withObject("/features/ports").put("hdmi", -1)))).containsExactly("features.ports.hdmi");
        assertThat(validator.check(laptop(n -> n.withObject("/features/ports").put("usbC", 0).put("thunderbolt", 0)))).isEmpty();
    }

    @Test
    void desktops_allInOnesMayHaveAScreen() {
        HardwareEntry allInOne = laptop(n -> {
            n.put("formFactor", "desktop");
            n.withObject("/upgrades").put("ram", "2");
            n.withObject("/features").put("displayIn", 24).putNull("batteryWh").putNull("batteryClaimedHours");
        });
        assertThat(validator.check(allInOne)).isEmpty();
        HardwareEntry tinyScreen = laptop(n -> {
            n.put("formFactor", "desktop");
            n.withObject("/features").put("displayIn", 12).putNull("batteryWh").putNull("batteryClaimedHours");
        });
        assertThat(fields(tinyScreen)).containsExactly("features.displayIn");
    }
}
