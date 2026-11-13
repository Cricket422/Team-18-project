package com.groupproject.hardwareapi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.groupproject.hardwareapi.dao.InMemoryPcPartDao;
import com.groupproject.hardwareapi.dao.PcPartDao;
import com.groupproject.hardwareapi.dto.BuildCheck;
import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.testing.RegressionTest;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The builds in pc-builder/known_builds.json, through {@link BuildServiceImpl} with the sample parts: the same builds
 * and expected answers as pipeline_source/parts/test_build_checks.py, so the Java and Python checks must agree.
 * Each part is checked by name too, so a changed sample file fails here rather than silently changing an answer.
 */
@UnitTest
@RegressionTest
class KnownBuildsTest {

    private static final PcPartDao PARTS = new InMemoryPcPartDao();
    private static final BuildService SERVICE = new BuildServiceImpl(PARTS);

    @TestFactory
    Stream<DynamicTest> knownBuilds() throws IOException {
        JsonNode known;
        try (InputStream in = KnownBuildsTest.class.getResourceAsStream("/pc-builder/known_builds.json")) {
            known = new ObjectMapper().readTree(in);
        }
        List<DynamicTest> tests = new ArrayList<>();
        for (JsonNode build : known.get("builds")) {
            tests.add(DynamicTest.dynamicTest(build.get("title").asText(), () -> {
                BuildCheckResult result = SERVICE.check(request(known.get("good"), build.get("changes")));
                Map<String, String> got = new LinkedHashMap<>();
                for (BuildCheck c : result.checks()) {
                    got.put(c.check(), c.status());
                }
                for (Map.Entry<String, JsonNode> e : build.get("expected").properties()) {
                    assertThat(got.get(e.getKey())).as(e.getKey() + " in " + result.checks())
                            .isEqualTo(e.getValue().asText());
                }
                if (!build.get("verdict").isNull()) {
                    assertThat(result.verdict()).isEqualTo(build.get("verdict").asText());
                }
                if (build.get("changes").isEmpty()) {   // the good build: every check that ran is listed
                    assertThat(got.keySet()).containsExactlyInAnyOrderElementsOf(
                            build.get("expected").properties().stream().map(Map.Entry::getKey).toList());
                }
            }));
        }
        return tests.stream();
    }

    /** "good" with the build's changes applied (null removes a part), checking every part's name. */
    private static BuildRequest request(JsonNode good, JsonNode changes) {
        Map<String, JsonNode> spec = new LinkedHashMap<>();
        good.properties().forEach(e -> spec.put(e.getKey(), e.getValue()));
        changes.properties().forEach(e -> spec.put(e.getKey(), e.getValue()));
        Map<String, List<String>> ids = new LinkedHashMap<>();
        spec.forEach((kind, value) -> {
            List<String> list = new ArrayList<>();
            if (!value.isNull()) {
                for (JsonNode part : value.isArray() ? value : List.of(value)) {
                    String id = part.get("id").asText();
                    PcPart found = PARTS.findParts(List.of(id)).get(id);
                    assertThat(found).as(part.get("name").asText() + " in sample-pc-parts.json").isNotNull();
                    assertThat(found.name()).isEqualTo(part.get("name").asText());
                    list.add(id);
                }
            }
            ids.put(kind, list);
        });
        return new BuildRequest(first(ids, "cpu"), first(ids, "motherboard"), ids.get("ram"), first(ids, "gpu"),
                first(ids, "psu"), first(ids, "case"), first(ids, "cooler"), ids.get("storage"));
    }

    private static String first(Map<String, List<String>> ids, String kind) {
        List<String> list = ids.get(kind);
        return list == null || list.isEmpty() ? null : list.get(0);
    }
}
