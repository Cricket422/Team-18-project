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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sends real HTTP requests through the whole app (controller -> service -> DAO), using the in-memory DAO
 * so no database is needed. Covers the JSON shapes, status codes and error bodies the website will see.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class ApiEndpointsTest {

    @Autowired
    private MockMvc mvc;

    private ResultActions postJson(String url, String json) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    // ------------------------------------------------------------ POST /api/recommendations/by-software

    @Test
    void bySoftware_returnsMatchingComputers() throws Exception {
        postJson("/api/recommendations/by-software",
                "{\"apps\": [\"Microsoft Flight Simulator 2024\", \"DaVinci Resolve\"]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].computerId").value("C022"))
                .andExpect(jsonPath("$[0].appsAtRecommended").value(1))
                .andExpect(jsonPath("$[0].formFactor").value("laptop"));
    }

    @Test
    void bySoftware_ignoresDuplicateNamesAndSpaces() throws Exception {
        postJson("/api/recommendations/by-software",
                "{\"apps\": [\"Microsoft Word\", \"Microsoft Word\", \" Steam \"], \"limit\": 10}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)));
    }

    @Test
    void bySoftware_unknownApp_is400WithTheBadNames() throws Exception {
        postJson("/api/recommendations/by-software", "{\"apps\": [\"Blender\", \"Photoshop\"]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.unknownApps", hasSize(1)))
                .andExpect(jsonPath("$.unknownApps[0]").value("Photoshop"));
    }

    @Test
    void bySoftware_emptyList_is400() throws Exception {
        postJson("/api/recommendations/by-software", "{\"apps\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("apps")));
    }

    @Test
    void bySoftware_limitTooHigh_is400() throws Exception {
        postJson("/api/recommendations/by-software", "{\"apps\": [\"Blender\"], \"limit\": 500}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("limit")));
    }

    @Test
    void bySoftware_malformedJson_is400() throws Exception {
        postJson("/api/recommendations/by-software", "{\"apps\": [")
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------ POST /api/recommendations/by-hardware

    @Test
    void byHardware_appliesEveryFilter() throws Exception {
        postJson("/api/recommendations/by-hardware",
                "{\"oses\": [\"Windows\"], \"formFactors\": [\"laptop\"], \"minRamGb\": 16, \"limit\": 10}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].computerId").value("C007"))
                .andExpect(jsonPath("$[1].ramGb").value(32.0));
    }

    @Test
    void byHardware_emptyBody_meansNoFilters_withDefaultLimitOf5() throws Exception {
        postJson("/api/recommendations/by-hardware", "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));
    }

    @Test
    void byHardware_invalidValues_is400ListingEachField() throws Exception {
        postJson("/api/recommendations/by-hardware", "{\"formFactors\": [\"tablet\"], \"minRamGb\": -1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("formFactors[0]")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("minRamGb")));
    }

    // ------------------------------------------------------------ GET /api/computers/{id}/apps

    @Test
    void appsRunningOn_defaultsToFiveNativeResults() throws Exception {
        mvc.perform(get("/api/computers/C063/apps"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].appName").value("Docker Desktop"));
    }

    @Test
    void appsRunningOn_canIncludeLinux() throws Exception {
        mvc.perform(get("/api/computers/C063/apps").param("includeLinux", "true").param("limit", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(11)))
                .andExpect(jsonPath("$[10].os").value("Linux"));
    }

    @Test
    void appsRunningOn_unknownComputer_is404() throws Exception {
        mvc.perform(get("/api/computers/C999/apps"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No computer with id 'C999'"));
    }

    @Test
    void appsRunningOn_badLimit_is400() throws Exception {
        mvc.perform(get("/api/computers/C063/apps").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem("limit must be at least 1")));
    }

    // ------------------------------------------------------------ GET /api/computers/{id}/compatibility

    @Test
    void compatibility_explainsWhatFails() throws Exception {
        mvc.perform(get("/api/computers/C063/compatibility").param("app", "Microsoft Flight Simulator 2024"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("Fails minimum"))
                .andExpect(jsonPath("$.issues", hasSize(3)))
                .andExpect(jsonPath("$.issues[0].component").value("ram"));
    }

    @Test
    void compatibility_unknownApp_is404() throws Exception {
        mvc.perform(get("/api/computers/C063/compatibility").param("app", "Not A Real App"))
                .andExpect(status().isNotFound());
    }

    @Test
    void compatibility_missingAppParameter_is400() throws Exception {
        mvc.perform(get("/api/computers/C063/compatibility"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------ GET /api/applications

    @Test
    void applications_listsAll_orFiltersByCategory() throws Exception {
        mvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)));
        mvc.perform(get("/api/applications").param("category", "Gaming"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].appName").value("Steam"));
    }

    // ------------------------------------------------------------ CORS

    @Test
    void browserFromAllowedOrigin_isAllowed() throws Exception {
        mvc.perform(options("/api/recommendations/by-software")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
