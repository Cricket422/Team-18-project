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
}
