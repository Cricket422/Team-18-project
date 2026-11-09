package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The CPU/GPU endpoints through the whole app (controller -> service -> DAO), with the in-memory DAOs.
 * The sample data has every CPU and GPU, plus the 8 sample apps and 8 sample computers.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class ComponentEndpointsTest {

    private static final String FLIGHT_SIM = "Microsoft Flight Simulator 2024";

    @Autowired
    private MockMvc mvc;

    // ------------------------------------------------------------ GET /api/components

    @Test
    void search_findsPartsByName_bestMatchFirst() throws Exception {
        mvc.perform(get("/api/components").param("q", "RTX 3060"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].componentId").value("gpu-rtx-3060"))
                .andExpect(jsonPath("$[0].score").value(16886))
                .andExpect(jsonPath("$[0].componentType").value("gpu"));
    }

    @Test
    void search_canBeLimitedToCpus() throws Exception {
        mvc.perform(get("/api/components").param("q", "i5 8500").param("type", "cpu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].componentId").value("cpu-i5-8500"))
                .andExpect(jsonPath("$[*].componentType", everyItem(is("cpu"))));
    }

    @Test
    void search_nothingFound_isAnEmptyList() throws Exception {
        mvc.perform(get("/api/components").param("q", "nonexistent part 9999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void search_badInput_is400() throws Exception {
        mvc.perform(get("/api/components").param("q", "  "))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/components").param("q", "rtx").param("type", "tpu"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem("type must be cpu or gpu")));
    }

    @Test
    void listAll_forTheDropdown() throws Exception {
        mvc.perform(get("/api/components/all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(501)));
        mvc.perform(get("/api/components/all").param("type", "GPU"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(243)))
                .andExpect(jsonPath("$[0].componentId").value("gpu-610m"))
                .andExpect(jsonPath("$[*].componentType", everyItem(is("gpu"))));
        mvc.perform(get("/api/components/all").param("type", "tpu"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getOne_andUnknownIs404() throws Exception {
        mvc.perform(get("/api/components/cpu-i5-8500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Intel Core i5-8500 @ 3.00GHz"))
                .andExpect(jsonPath("$.cores").value(6));
        mvc.perform(get("/api/components/gpu-nope"))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------ GET /api/components/{id}/software

    @Test
    void software_explainsWhyAPartFallsShort() throws Exception {
        mvc.perform(get("/api/components/gpu-uhd-630/software").param("os", "Windows").param("app", FLIGHT_SIM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.component.componentId").value("gpu-uhd-630"))
                .andExpect(jsonPath("$.apps", hasSize(1)))
                .andExpect(jsonPath("$.apps[0].verdict").value("Below minimum"))
                .andExpect(jsonPath("$.apps[0].minScore").value(9636))
                .andExpect(jsonPath("$.apps[0].reasons", hasSize(2)));
    }

    @Test
    void software_withNoAppsListed_checksEveryApp() throws Exception {
        mvc.perform(get("/api/components/gpu-rtx-3060/software"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.os").value("Windows"))
                .andExpect(jsonPath("$.apps", hasSize(8)))
                .andExpect(jsonPath("$.summary['Meets recommended']").value(3))
                .andExpect(jsonPath("$.summary['No specific requirement']").value(4));
    }

    @Test
    void software_severalApps() throws Exception {
        mvc.perform(get("/api/components/cpu-i5-8500/software").param("app", "Blender", FLIGHT_SIM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apps[0].appName").value("Blender"))
                .andExpect(jsonPath("$.apps[0].verdict").value("Meets minimum"))
                .andExpect(jsonPath("$.apps[1].verdict").value("Below minimum"));
    }

    @Test
    void software_badInput() throws Exception {
        mvc.perform(get("/api/components/gpu-rtx-3060/software").param("app", "Photoshop"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.unknownApps[0]").value("Photoshop"));
        mvc.perform(get("/api/components/gpu-rtx-3060/software").param("os", "Android"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/components/gpu-nope/software"))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------ GET /api/computers/{id}/upgrades

    @Test
    void upgrades_toMinimum_suggestPartsThatFit() throws Exception {
        mvc.perform(get("/api/computers/C063/upgrades").param("app", FLIGHT_SIM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVerdict").value("Fails minimum"))
                .andExpect(jsonPath("$.target").value("minimum"))
                .andExpect(jsonPath("$.parts[0].component").value("cpu"))
                .andExpect(jsonPath("$.parts[0].needsUpgrade").value(true))
                .andExpect(jsonPath("$.parts[0].requiredScore").value(10689))
                .andExpect(jsonPath("$.parts[0].upgradePossible").value("Possibly"))
                // only 8th-9th gen Intel chips fit this LGA1151 socket
                .andExpect(jsonPath("$.parts[0].suggestions[0].componentId").value("cpu-i7-8700"))
                .andExpect(jsonPath("$.parts[0].suggestions", hasSize(5)))
                .andExpect(jsonPath("$.parts[1].component").value("gpu"))
                .andExpect(jsonPath("$.parts[1].suggestions[0].componentId").value("gpu-gtx-970"))
                .andExpect(jsonPath("$.parts[1].upgradeNote").value("Low-profile PCIe cards only"))
                .andExpect(jsonPath("$.otherIssues[0].component").value("ram"));
    }

    @Test
    void upgrades_toRecommended_raiseTheBar() throws Exception {
        mvc.perform(get("/api/computers/C063/upgrades").param("app", FLIGHT_SIM).param("target", "recommended"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[0].requiredScore").value(17416))
                .andExpect(jsonPath("$.parts[0].suggestions", hasSize(1)))
                .andExpect(jsonPath("$.parts[0].suggestions[0].componentId").value("cpu-i9-9900k"))
                .andExpect(jsonPath("$.parts[1].suggestions[0].componentId").value("gpu-rx-5700-xt"));
    }

    @Test
    void upgrades_laptopPartsCantBeSwapped() throws Exception {
        mvc.perform(get("/api/computers/C048/upgrades").param("app", FLIGHT_SIM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[*].upgradePossible", everyItem(is("No"))))
                .andExpect(jsonPath("$.parts[0].suggestions", empty()))
                .andExpect(jsonPath("$.parts[1].suggestions", empty()));
    }

    @Test
    void upgrades_appNotAvailableOnThisOs_explainsInsteadOfSuggesting() throws Exception {
        mvc.perform(get("/api/computers/C042/upgrades").param("app", FLIGHT_SIM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", notNullValue()))
                .andExpect(jsonPath("$.parts", empty()));
    }

    @Test
    void upgrades_badInput() throws Exception {
        mvc.perform(get("/api/computers/C063/upgrades").param("app", FLIGHT_SIM).param("target", "max"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/computers/C999/upgrades").param("app", FLIGHT_SIM))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/computers/C063/upgrades").param("app", "Not A Real App"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/computers/C063/upgrades"))
                .andExpect(status().isBadRequest());
    }
}
