package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/recommendations/pc-build through the whole app, with the in-memory sample parts (69 parts, so the
 * choices are few: the full data gives newer and closer matches) and sample apps. No login or CSRF token.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class PcBuildRecommendationEndpointsTest {

    static final String FLIGHT_SIM = "Microsoft Flight Simulator 2024";

    @Autowired
    private MockMvc mvc;

    private ResultActions suggest(String body) throws Exception {
        return mvc.perform(post("/api/recommendations/pc-build").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void oneBuildPerCpuMaker_eachEnoughForTheApps() throws Exception {
        suggest("{\"apps\": [\"" + FLIGHT_SIM + "\", \"Blender\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.target").value("recommended"))
                .andExpect(jsonPath("$.os").value("Windows"))
                .andExpect(jsonPath("$.needs.cpuScore").value(17416))       // Flight Simulator's recommended CPU
                .andExpect(jsonPath("$.needs.gpuScore").value(16026))
                .andExpect(jsonPath("$.needs.ramGb").value(32))              // Blender's recommended RAM
                .andExpect(jsonPath("$.builds[*].brand", contains("AMD", "Intel")))
                .andExpect(jsonPath("$.builds[*].check.verdict", everyItem(not("won't work"))))
                .andExpect(jsonPath("$.builds[*].shortfalls", everyItem(empty())))
                .andExpect(jsonPath("$.builds[0].parts[*].slot",
                        contains("cpu", "gpu", "motherboard", "ram", "storage", "psu", "case", "cooler")))
                .andExpect(jsonPath("$.builds[0].parts[0].part.name").value("AMD Ryzen 5 3600X"))
                .andExpect(jsonPath("$.builds[0].parts[0].why", containsString("at least 17416")))
                .andExpect(jsonPath("$.builds[1].parts[0].part.name").value("Intel Core i5 12400F"))
                .andExpect(jsonPath("$.builds[1].parts[1].part.name")
                        .value("Asus STRIX GAMING Advanced GeForce RTX 2070 8GB GDDR6 Black"))
                .andExpect(jsonPath("$.builds[1].software.apps", hasSize(2)))
                .andExpect(jsonPath("$.builds[1].software.apps[*].verdict", everyItem(not("Below minimum"))))
                .andExpect(jsonPath("$.notes[0]", containsString("no prices")));
    }

    @Test
    void lightApps_noGraphicsCard_whenTheCpuHasGraphics() throws Exception {
        suggest("{\"apps\": [\"Microsoft Word\"], \"target\": \"minimum\", \"brand\": \"AMD\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.builds", hasSize(1)))
                .andExpect(jsonPath("$.builds[0].brand").value("AMD"))
                .andExpect(jsonPath("$.builds[0].parts[*].slot", not(hasItem("gpu"))))
                .andExpect(jsonPath("$.builds[0].notes[0]", containsString("No graphics card")))
                .andExpect(jsonPath("$.builds[0].software.apps[0].verdict").value("Meets minimum"))
                .andExpect(jsonPath("$.needs.ramGb").value(8))
                .andExpect(jsonPath("$.needs.storageGb").value(256));
    }

    @Test
    void appsNoPcCanRun_areListed() throws Exception {
        suggest("{\"apps\": [\"" + FLIGHT_SIM + "\"], \"os\": \"Linux\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notPossible", contains(FLIGHT_SIM + ": not available on Linux")))
                .andExpect(jsonPath("$.builds", empty()))
                .andExpect(jsonPath("$.notes", hasItem(containsString("nothing to build for"))));
    }

    @Test
    void everySuggestedPart_isARealPartWithAReason() throws Exception {
        suggest("{\"apps\": [\"Steam\"], \"brand\": \"Intel\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.builds[0].parts[*].part.partId", everyItem(org.hamcrest.Matchers.matchesPattern("[0-9a-f-]{36}"))))
                .andExpect(jsonPath("$.builds[0].parts[*].why", everyItem(not(org.hamcrest.Matchers.emptyString()))))
                .andExpect(jsonPath("$.builds[0].check.missing", empty()));
    }

    @Test
    void newPartsOnly_usesCurrentPlatforms() throws Exception {
        // the sample's cheapest Intel CPUs (8th gen, LGA 1151) are on an old platform, so they're never considered
        suggest("{\"apps\": [\"Microsoft Word\"], \"target\": \"minimum\", \"newParts\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes", hasItem(containsString("New parts only"))))
                .andExpect(jsonPath("$.builds", hasSize(2)))
                .andExpect(jsonPath("$.builds[*].parts[0].part.socket",
                        everyItem(org.hamcrest.Matchers.in(java.util.List.of("AM4", "AM5", "LGA 1700", "LGA 1851")))));
        suggest("{\"apps\": [\"Microsoft Word\"], \"newParts\": \"maybe\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void badInput_is400() throws Exception {
        suggest("{\"apps\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("apps"));
        suggest("{\"apps\": [\"Blender\"], \"target\": \"maximum\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must be minimum or recommended"));
        suggest("{\"apps\": [\"Blender\"], \"os\": \"macOS\"}")
                .andExpect(status().isBadRequest());
        suggest("{\"apps\": [\"Blender\"], \"brand\": \"Apple\"}")
                .andExpect(status().isBadRequest());
        suggest("{\"apps\": [\"Nope\"]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.unknownApps", contains("Nope")));
    }

    @Test
    void browserOnlyApps_stillGetABasicBuild() throws Exception {
        // Word runs in the browser on Linux: nothing to meet, so the least powerful working build is suggested
        suggest("{\"apps\": [\"Microsoft Word\"], \"os\": \"Linux\", \"brand\": \"Intel\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notPossible", empty()))
                .andExpect(jsonPath("$.builds", hasSize(1)))
                .andExpect(jsonPath("$.builds[0].check.verdict", not("won't work")));
    }
}
