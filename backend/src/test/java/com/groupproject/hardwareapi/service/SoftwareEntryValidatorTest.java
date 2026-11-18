package com.groupproject.hardwareapi.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.groupproject.hardwareapi.dto.EntryIssue;
import com.groupproject.hardwareapi.dto.SoftwareEntry;
import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rules a software entry must pass before it can be approved, using the real parts and apps from the sample
 * catalogue. Each test starts from a complete, valid new app (or the catalogue's own Blender) and breaks one thing.
 */
@SpringBootTest
@ActiveProfiles("in-memory")
@IntegrationTest
class SoftwareEntryValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private SoftwareEntryValidator validator;

    @Autowired
    private AdminSoftwareService service;

    /** The valid new app with one change made to its JSON. */
    private static SoftwareEntry app(Consumer<ObjectNode> change) {
        try {
            ObjectNode node = (ObjectNode) JSON.readTree(SoftwareEntryFixtures.VALID_NEW_APP);
            change.accept(node);
            return JSON.treeToValue(node, SoftwareEntry.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static ObjectNode platform(ObjectNode app, int i) {
        return (ObjectNode) app.get("platforms").get(i);
    }

    private static ObjectNode windowsMin(ObjectNode app) {
        return (ObjectNode) platform(app, 0).get("minimum");
    }

    private List<String> fields(SoftwareEntry e) {
        return validator.check(e).stream().map(EntryIssue::field).toList();
    }

    private List<String> messages(SoftwareEntry e) {
        return validator.check(e).stream().map(i -> i.field() + " " + i.message()).toList();
    }

    @Test
    void aCompleteNewApp_hasNoIssues() {
        assertThat(validator.check(app(n -> { }))).isEmpty();
    }

    @Test
    void aDraftWithOnlyAName_listsEverythingMissing() {
        List<String> fields = fields(new SoftwareEntry("new", null, "Paint Studio", null, null, null, null, null));
        assertThat(fields).contains("category", "appType", "sourceUrl", "platforms");
    }

    // ------------------------------------------------------------ which app

    @Test
    void aNewApp_mustNotAlreadyBeInTheCatalogue() {
        assertThat(messages(app(n -> n.put("appName", "blender"))))
                .contains("appName is already in the catalogue (app 53): edit that app instead");
        assertThat(fields(app(n -> n.put("appId", 53)))).contains("appId");
        assertThat(fields(app(n -> n.put("kind", "rename")))).contains("kind");
    }

    @Test
    void anEdit_needsARealApp_andKeepsItsName() {
        assertThat(fields(app(n -> n.put("kind", "edit")))).contains("appId");
        assertThat(fields(app(n -> n.put("kind", "edit").put("appId", 99_999)))).contains("appId");
        assertThat(messages(app(n -> n.put("kind", "edit").put("appId", 53))))
                .anyMatch(m -> m.startsWith("appName can't be changed") && m.endsWith("'Blender'"));
    }

    @Test
    void anEdit_mayLeaveTheAppTypeAlone_butANewAppMayNot() {
        assertThat(fields(app(n -> n.remove("appType")))).contains("appType");
        SoftwareEntry blender = service.current(53);
        assertThat(blender.appType()).isNull();
        assertThat(fields(blender)).doesNotContain("appType");
    }

    @Test
    void anEditThatChangesNothing_isAnIssue_andOneChangeFixesIt() {
        SoftwareEntry blender = service.current(53);
        assertThat(messages(blender)).containsExactly("platforms this edit doesn't change anything the catalogue shows");

        SoftwareEntry.Platform linux = blender.platforms().get(2);
        SoftwareEntry.Requirements min = linux.minimum();
        SoftwareEntry.Platform changed = new SoftwareEntry.Platform(linux.os(), linux.availability(),
                linux.osVersions(), null, null, new SoftwareEntry.Requirements(min.cpuText(), null, null, null,
                new java.math.BigDecimal("16"), min.gpuText(), null, min.vramGb(), null, null, min.storageGb(), null),
                linux.recommended(), linux.notes(), linux.sourceUrl());
        SoftwareEntry edited = new SoftwareEntry(blender.kind(), blender.appId(), blender.appName(),
                blender.category(), null, null, blender.sourceUrl(),
                List.of(blender.platforms().get(0), blender.platforms().get(1), changed));
        assertThat(validator.check(edited)).isEmpty();
    }

    // ------------------------------------------------------------ about the app

    @Test
    void category_type_andLink_comeFromTheAllowedLists() {
        assertThat(fields(app(n -> n.put("category", "Games")))).contains("category");
        assertThat(fields(app(n -> n.put("appType", "Plugin")))).contains("appType");
        assertThat(fields(app(n -> n.put("sourceUrl", "ftp://example.com")))).contains("sourceUrl");
        assertThat(fields(app(n -> n.put("appName", "X")))).contains("appName");
    }

    // ------------------------------------------------------------ one row per OS

    @Test
    void needsOneRowPerOs() {
        assertThat(messages(app(n -> ((ArrayNode) n.get("platforms")).remove(2))))
                .anyMatch(m -> m.startsWith("platforms needs a row for Linux"));
        assertThat(messages(app(n -> platform(n, 2).put("os", "Windows"))))
                .contains("platforms[2].os Windows is listed twice");
        assertThat(fields(app(n -> platform(n, 2).put("os", "ChromeOS")))).contains("platforms[2].os");
    }

    @Test
    void mustBeAvailableSomewhere() {
        assertThat(messages(app(n -> {
            for (int i = 0; i < 3; i++) {
                ObjectNode p = platform(n, i);
                p.put("availability", "Not available");
                p.remove(List.of("minimum", "recommended", "minOsVersion", "appleSiliconOnly"));
            }
        }))).contains("platforms the app must be available on at least one OS");
    }

    @Test
    void browserAndNotAvailableRows_haveNoRequirements() {
        List<String> fields = fields(app(n -> platform(n, 0).put("availability", "Browser")));
        assertThat(fields).contains("platforms[0].minimum", "platforms[0].recommended", "platforms[0].minOsVersion");
        assertThat(fields(app(n -> platform(n, 1).put("availability", "Not available"))))
                .contains("platforms[1].minimum", "platforms[1].appleSiliconOnly");
        // unticked boxes don't count as requirements
        assertThat(validator.check(app(n -> platform(n, 2).putObject("minimum").put("avx2", false)))).isEmpty();
    }

    @Test
    void nativeRows_needTheirOsVersions_inRange() {
        assertThat(fields(app(n -> platform(n, 0).remove("osVersions")))).contains("platforms[0].osVersions");
        assertThat(fields(app(n -> platform(n, 0).put("minOsVersion", 12)))).contains("platforms[0].minOsVersion");
        assertThat(fields(app(n -> platform(n, 1).put("minOsVersion", 9)))).contains("platforms[1].minOsVersion");
        assertThat(validator.check(app(n -> platform(n, 0).remove("minOsVersion")))).isEmpty();   // optional
    }

    @Test
    void linuxHasNoVersionNumber_andAppleSiliconIsOnlyForMacs() {
        assertThat(fields(app(n -> platform(n, 2).put("availability", "Native").put("minOsVersion", 22))))
                .contains("platforms[2].minOsVersion");
        assertThat(fields(app(n -> platform(n, 0).put("appleSiliconOnly", true))))
                .contains("platforms[0].appleSiliconOnly");
    }

    // ------------------------------------------------------------ requirements

    @Test
    void partsMustBeInTheDatabase_ofTheRightType() {
        assertThat(fields(app(n -> windowsMin(n).putArray("cpuComponentIds").add("cpu-made-up"))))
                .contains("platforms[0].minimum.cpuComponentIds[0]");
        assertThat(fields(app(n -> windowsMin(n).putArray("gpuComponentIds").add("cpu-i5-8400"))))
                .contains("platforms[0].minimum.gpuComponentIds[0]");
        assertThat(messages(app(n -> windowsMin(n).putArray("cpuComponentIds").add("cpu-i5-8400").add("cpu-i5-8400"))))
                .contains("platforms[0].minimum.cpuComponentIds[1] is listed twice");
        assertThat(fields(app(n -> windowsMin(n).putArray("cpuComponentIds").add("cpu-i5-8400").add("cpu-ryzen-5-2600")
                .add("cpu-i5-8400t").add("cpu-ryzen-5-5600")))).contains("platforms[0].minimum.cpuComponentIds");
    }

    @Test
    void wordingAndPickedParts_dontMix() {
        assertThat(fields(app(n -> windowsMin(n).put("cpuText", "Any 64-bit CPU"))))
                .contains("platforms[0].minimum.cpuText");
        assertThat(fields(app(n -> windowsMin(n).put("gpuText", "DirectX 11 GPU"))))
                .contains("platforms[0].minimum.gpuText");
        assertThat(validator.check(app(n -> windowsMin(n).put("cpuText", "Any 64-bit CPU")
                .remove(List.of("cpuComponentIds", "cpuCores"))))).isEmpty();
    }

    @Test
    void numbersInRange_andRecommendedAtLeastMinimum() {
        assertThat(fields(app(n -> windowsMin(n).put("ramGb", 0.1)))).contains("platforms[0].minimum.ramGb");
        assertThat(fields(app(n -> windowsMin(n).put("cpuCores", 0)))).contains("platforms[0].minimum.cpuCores");
        assertThat(fields(app(n -> windowsMin(n).put("storageGb", 0)))).contains("platforms[0].minimum.storageGb");
        assertThat(fields(app(n -> windowsMin(n).put("vramGb", 500)))).contains("platforms[0].minimum.vramGb");
        assertThat(messages(app(n -> windowsMin(n).put("ramGb", 32))))
                .contains("platforms[0].recommended.ramGb must be at least the minimum (32)");
        assertThat(fields(app(n -> windowsMin(n).put("cpuCores", 8)))).contains("platforms[0].recommended.cpuCores");
        assertThat(fields(app(n -> windowsMin(n).put("storageGb", 20)))).contains("platforms[0].recommended.storageGb");
    }

    @Test
    void recommendedParts_mustBeAtLeastAsFastAsTheMinimum() {
        // Radeon RX 580 (8,782) is slower than the minimum GeForce GTX 1060 (10,017)
        assertThat(messages(app(n -> ((ObjectNode) platform(n, 0).get("recommended")).putArray("gpuComponentIds")
                .add("gpu-rx-580"))))
                .contains("platforms[0].recommended.gpuComponentIds must be at least as fast as the minimum"
                        + " (benchmark score 8782 < 10017)");
        // the slowest alternative counts: Core i5-8400 (9,235) against a minimum of i5-8400 or Ryzen 5 2600
        assertThat(validator.check(app(n -> ((ObjectNode) platform(n, 0).get("recommended"))
                .putArray("cpuComponentIds").add("cpu-i5-8400")))).isEmpty();
        assertThat(fields(app(n -> ((ObjectNode) platform(n, 0).get("recommended")).putArray("cpuComponentIds")
                .add("cpu-i5-8400t")))).contains("platforms[0].recommended.cpuComponentIds");
    }

    @Test
    void directX_isOnlyForWindows() {
        assertThat(fields(app(n -> windowsMin(n).put("directX", 8)))).contains("platforms[0].minimum.directX");
        assertThat(messages(app(n -> ((ObjectNode) platform(n, 1).get("minimum")).put("directX", 12))))
                .contains("platforms[1].minimum.directX is only for Windows");
    }

    @Test
    void perOsLinks_mustBeHttp() {
        assertThat(fields(app(n -> platform(n, 2).put("sourceUrl", "example.com")))).contains("platforms[2].sourceUrl");
    }
}
