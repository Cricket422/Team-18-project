package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import com.groupproject.hardwareapi.testing.RegressionTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "My computers", "My software" and the check that combines them, through the whole app (in-memory). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class SavedItemsEndpointsTest {

    @Autowired
    private MockMvc mvc;

    private MockHttpSession newUser() throws Exception {
        String email = "saved-" + UUID.randomUUID() + "@example.com";
        return (MockHttpSession) mvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "a long enough password", "displayName": "T"}""".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession s, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req,
                               String json) throws Exception {
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(req.with(csrf()).session(s));
    }

    private long addComputer(MockHttpSession s, String json) throws Exception {
        String body = send(s, post("/api/me/computers"), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"userComputerId\":(\\d+).*", "$1"));
    }

    // ------------------------------------------------------------ computers

    @Test
    void addComputer_returnsCatalogueDetails_andTheFirstIsPrimary() throws Exception {
        MockHttpSession s = newUser();
        send(s, post("/api/me/computers"), "{\"computerId\": \"c063\", \"nickname\": \"Study PC\", \"ramGb\": 16}")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.computerId").value("C063"))
                .andExpect(jsonPath("$.brand").value("HP"))
                .andExpect(jsonPath("$.nickname").value("Study PC"))
                .andExpect(jsonPath("$.stockRamGb").value(8.0))
                .andExpect(jsonPath("$.ramGb").value(16))
                .andExpect(jsonPath("$.primary").value(true));
        send(s, post("/api/me/computers"), "{\"computerId\": \"C048\"}")
                .andExpect(jsonPath("$.primary").value(false))
                .andExpect(jsonPath("$.ramGb").value(8.0));   // no upgrade recorded: stock RAM
    }

    @Test
    void addComputer_badInput_is400() throws Exception {
        MockHttpSession s = newUser();
        send(s, post("/api/me/computers"), "{\"computerId\": \"C999\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("computerId"));
        send(s, post("/api/me/computers"), "{\"computerId\": \"C063\", \"ramGb\": -4}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("ramGb"));
    }

    @Test
    void listUpdatePrimaryRemove() throws Exception {
        MockHttpSession s = newUser();
        long desktop = addComputer(s, "{\"computerId\": \"C063\"}");
        long laptop = addComputer(s, "{\"computerId\": \"C048\"}");

        send(s, put("/api/me/computers/" + laptop), "{\"nickname\": \"Laptop\", \"ramGb\": 16}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("Laptop"))
                .andExpect(jsonPath("$.ramGb").value(16));
        send(s, post("/api/me/computers/" + laptop + "/primary"), null)
                .andExpect(jsonPath("$.primary").value(true));
        mvc.perform(get("/api/me/computers").session(s))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].userComputerId").value(laptop))
                .andExpect(jsonPath("$[1].primary").value(false));

        send(s, delete("/api/me/computers/" + laptop), null).andExpect(status().isNoContent());
        mvc.perform(get("/api/me/computers").session(s))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].userComputerId").value(desktop))
                .andExpect(jsonPath("$[0].primary").value(true));   // promoted
    }

    // Bug fixed (test plan T8-22, defect D-05): if the answer to a save was lost and the user pressed Save again,
    // the same computer was saved twice. Each model is now saved once per user, and a repeat answers 200.
    @Test
    @RegressionTest
    void addComputer_sameModelAgain_returnsTheOneAlreadySaved_with200() throws Exception {
        MockHttpSession s = newUser();
        long first = addComputer(s, "{\"computerId\": \"C063\", \"nickname\": \"Study PC\"}");
        send(s, post("/api/me/computers"), "{\"computerId\": \"c063\", \"nickname\": \"Other name\"}")
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.userComputerId").value(first))
                .andExpect(jsonPath("$.nickname").value("Study PC"));   // left unchanged
        mvc.perform(get("/api/me/computers").session(s)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void someoneElsesComputer_lookLikeItDoesntExist() throws Exception {
        MockHttpSession sam = newUser();
        MockHttpSession priya = newUser();
        long samsPc = addComputer(sam, "{\"computerId\": \"C063\"}");

        mvc.perform(get("/api/me/computers/" + samsPc).session(priya)).andExpect(status().isNotFound());
        send(priya, put("/api/me/computers/" + samsPc), "{\"nickname\": \"mine\"}").andExpect(status().isNotFound());
        send(priya, delete("/api/me/computers/" + samsPc), null).andExpect(status().isNotFound());
        mvc.perform(get("/api/me/computers").session(priya)).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/me/computers/" + samsPc).session(sam)).andExpect(status().isOk());
    }

    // ------------------------------------------------------------ apps

    @Test
    void apps_addTwice_listRemove() throws Exception {
        MockHttpSession s = newUser();
        send(s, post("/api/me/apps"), "{\"appName\": \"Blender\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.appId").value(53))
                .andExpect(jsonPath("$.category").value("Creative"));
        send(s, post("/api/me/apps"), "{\"appName\": \"Blender\"}").andExpect(status().isOk());   // already saved
        mvc.perform(get("/api/me/apps").session(s)).andExpect(jsonPath("$", hasSize(1)));

        send(s, delete("/api/me/apps/53"), null).andExpect(status().isNoContent());
        send(s, delete("/api/me/apps/53"), null).andExpect(status().isNotFound());
    }

    @Test
    void apps_unknownName_is400() throws Exception {
        send(newUser(), post("/api/me/apps"), "{\"appName\": \"Photoshop\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.unknownApps[0]").value("Photoshop"));
    }

    // ------------------------------------------------------------ check

    @Test
    void check_usesThePrimaryComputer_andTheUsersRamUpgrade() throws Exception {
        MockHttpSession s = newUser();
        addComputer(s, "{\"computerId\": \"C063\", \"ramGb\": 16}");
        send(s, post("/api/me/apps"), "{\"appName\": \"DaVinci Resolve\"}");
        send(s, post("/api/me/apps"), "{\"appName\": \"Microsoft Flight Simulator 2024\"}");

        mvc.perform(get("/api/me/check").session(s))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.computer.computerId").value("C063"))
                .andExpect(jsonPath("$.apps", hasSize(2)))
                // DaVinci only needed 16 GB of RAM: the upgrade fixes it
                .andExpect(jsonPath("$.apps[0].appName").value("DaVinci Resolve"))
                .andExpect(jsonPath("$.apps[0].stockVerdict").value("Fails minimum"))
                .andExpect(jsonPath("$.apps[0].verdict").value("Meets minimum"))
                .andExpect(jsonPath("$.apps[0].fixedByUpgrades[0].component").value("ram"))
                // Flight Simulator still fails on CPU and GPU
                .andExpect(jsonPath("$.apps[1].verdict").value("Fails minimum"))
                .andExpect(jsonPath("$.apps[1].issues", hasSize(2)))
                .andExpect(jsonPath("$.summary['Meets minimum']").value(1))
                .andExpect(jsonPath("$.summary['Fails minimum']").value(1));
    }

    @Test
    void check_aChosenComputer_andNoComputerYet() throws Exception {
        MockHttpSession s = newUser();
        mvc.perform(get("/api/me/check").session(s))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Save a computer first (POST /api/me/computers)"));
        addComputer(s, "{\"computerId\": \"C063\"}");
        long laptop = addComputer(s, "{\"computerId\": \"C048\"}");
        mvc.perform(get("/api/me/check").param("computer", String.valueOf(laptop)).session(s))
                .andExpect(jsonPath("$.computer.computerId").value("C048"));
    }

    @Test
    void demoUserSam_hasHisComputersAndApps() throws Exception {
        MockHttpSession sam = (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"sam@example.com\", \"password\": \"demo-password\"}"))
                .andReturn().getRequest().getSession(false);
        mvc.perform(get("/api/me/computers").session(sam))
                .andExpect(jsonPath("$[0].nickname").value("Study PC"))
                .andExpect(jsonPath("$[0].ramGb").value(16));
        mvc.perform(get("/api/me/check").session(sam))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apps", hasSize(5)));
    }

    @Test
    void everything_needsLogin() throws Exception {
        mvc.perform(get("/api/me/computers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/apps")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/check")).andExpect(status().isUnauthorized());
    }
}
