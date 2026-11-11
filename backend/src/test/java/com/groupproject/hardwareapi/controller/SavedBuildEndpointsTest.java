package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "My PC builds" through the whole app (in-memory), with parts from sample-pc-parts.json. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class SavedBuildEndpointsTest {

    static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";      // AMD Ryzen 7 7800X3D
    static final String BOARD = "578fa78a-0ece-4592-ac81-d9bfbf4ace8e";
    static final String RAM = "ef29d4c6-3a70-42cc-9952-34d38eeed6ad";
    static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";
    static final String PSU = "14850433-fda4-4b97-9f26-5565dc606b19";
    static final String CASE = "af6bc043-68a5-4e6f-a632-65fc79050cea";
    static final String COOLER = "0b849da6-5d34-4623-b50d-8565cbbfdefe";
    static final String HDD = "6dd0af31-deb3-4af5-9f94-a234c4426f95";
    static final String INTEL_BOARD = "000deb7d-a2c6-4134-9d33-ffc0508cb277";

    static final String GOOD_BUILD = """
            {"name": "Gaming PC", "cpu": "%s", "motherboard": "%s", "ram": ["%s"], "gpu": "%s", "psu": "%s",
             "case": "%s", "cooler": "%s", "storage": ["%s"]}
            """.formatted(CPU, BOARD, RAM, GPU, PSU, CASE, COOLER, HDD);

    @Autowired
    private MockMvc mvc;

    private MockHttpSession newUser() throws Exception {
        String email = "builds-" + UUID.randomUUID() + "@example.com";
        return (MockHttpSession) mvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "a long enough password", "displayName": "T"}""".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession s, MockHttpServletRequestBuilder req, String json) throws Exception {
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(req.with(csrf()).session(s));
    }

    private long save(MockHttpSession s, String json) throws Exception {
        String body = send(s, post("/api/me/builds"), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("^\\{\"buildId\":(\\d+).*", "$1").trim());
    }

    @Test
    void save_returnsTheBuildChecked() throws Exception {
        MockHttpSession s = newUser();
        send(s, post("/api/me/builds"), GOOD_BUILD)
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.buildId").isNumber())
                .andExpect(jsonPath("$.name").value("Gaming PC"))
                .andExpect(jsonPath("$.check.verdict").value("works"))
                .andExpect(jsonPath("$.check.checks", hasSize(12)))
                .andExpect(jsonPath("$.check.parts.cpu[0].name").value("AMD Ryzen 7 7800X3D"))
                .andExpect(jsonPath("$.retiredParts", empty()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void listGetUpdateDelete() throws Exception {
        MockHttpSession s = newUser();
        long first = save(s, "{\"name\": \"Just a CPU\", \"cpu\": \"" + CPU + "\"}");
        long second = save(s, GOOD_BUILD);
        send(s, get("/api/me/builds"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("Gaming PC", "Just a CPU")))   // newest first
                .andExpect(jsonPath("$[1].check.missing", hasSize(6)));   // everything but the CPU
        send(s, put("/api/me/builds/" + first), "{\"name\": \"  Board and CPU  \", \"cpu\": \"%s\", \"motherboard\": \"%s\"}"
                        .formatted(CPU, INTEL_BOARD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Board and CPU"))
                .andExpect(jsonPath("$.check.verdict").value("won't work"))      // saved as it is: the user can fix it
                .andExpect(jsonPath("$.check.checks[0].check").value("cpu_socket"));
        send(s, get("/api/me/builds/" + first), null)
                .andExpect(jsonPath("$.check.parts.motherboard[0].partId").value(INTEL_BOARD));
        send(s, delete("/api/me/builds/" + second), null).andExpect(status().isNoContent());
        send(s, get("/api/me/builds/" + second), null).andExpect(status().isNotFound());
        send(s, get("/api/me/builds"), null).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void badInput_is400() throws Exception {
        MockHttpSession s = newUser();
        send(s, post("/api/me/builds"), "{\"name\": \"Empty\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("add at least one part to save a build"));
        send(s, post("/api/me/builds"), "{\"name\": \" \", \"cpu\": \"" + CPU + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        send(s, post("/api/me/builds"), "{\"name\": \"" + "x".repeat(61) + "\", \"cpu\": \"" + CPU + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        send(s, post("/api/me/builds"), "{\"name\": \"Wrong\", \"cpu\": \"" + GPU + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("cpu"));
        send(s, post("/api/me/builds"), "{\"name\": \"Unknown\", \"storage\": [\"" + HDD + "\", \"nope\"]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("storage[1]"));
        send(s, get("/api/me/builds"), null).andExpect(jsonPath("$", empty()));   // nothing was saved
    }

    @Test
    void atMost20Builds() throws Exception {
        MockHttpSession s = newUser();
        for (int i = 0; i < 20; i++) {
            save(s, "{\"name\": \"Build " + i + "\", \"cpu\": \"" + CPU + "\"}");
        }
        send(s, post("/api/me/builds"), "{\"name\": \"One too many\", \"cpu\": \"" + CPU + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("you can save at most 20 builds"));
    }

    @Test
    void usersOnlyReachTheirOwnBuilds() throws Exception {
        MockHttpSession sam = newUser();
        MockHttpSession priya = newUser();
        long samsBuild = save(sam, GOOD_BUILD);
        send(priya, get("/api/me/builds/" + samsBuild), null).andExpect(status().isNotFound());
        send(priya, put("/api/me/builds/" + samsBuild), GOOD_BUILD.replace("Gaming PC", "Mine now"))
                .andExpect(status().isNotFound());
        send(priya, delete("/api/me/builds/" + samsBuild), null).andExpect(status().isNotFound());
        send(priya, get("/api/me/builds/" + samsBuild + "/software"), null).andExpect(status().isNotFound());
        send(priya, get("/api/me/builds"), null).andExpect(jsonPath("$", empty()));
        send(sam, get("/api/me/builds/" + samsBuild), null).andExpect(jsonPath("$.name").value("Gaming PC"));
    }

    @Test
    void needsALogin_andCsrfForChanges() throws Exception {
        mvc.perform(get("/api/me/builds")).andExpect(status().isUnauthorized());
        MockHttpSession s = newUser();
        mvc.perform(post("/api/me/builds").session(s).contentType(MediaType.APPLICATION_JSON).content(GOOD_BUILD))
                .andExpect(status().isForbidden());
    }

    @Test
    void software_checksYourSavedApps_orEveryApp() throws Exception {
        MockHttpSession s = newUser();
        long id = save(s, GOOD_BUILD);
        send(s, get("/api/me/builds/" + id + "/software"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apps", hasSize(8)));                       // no saved apps: every app
        send(s, post("/api/me/apps"), "{\"appName\": \"Blender\"}").andExpect(status().isCreated());
        send(s, get("/api/me/builds/" + id + "/software").param("os", "Linux"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.os").value("Linux"))
                .andExpect(jsonPath("$.apps[*].appName", contains("Blender")));
        send(s, get("/api/me/builds/" + id + "/software").param("os", "macOS"), null)
                .andExpect(status().isBadRequest());
        long noCpu = save(s, "{\"name\": \"Card only\", \"gpu\": \"" + GPU + "\"}");
        send(s, get("/api/me/builds/" + noCpu + "/software"), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("cpu"));
    }

    @Test
    void history_recordsUpgrades() throws Exception {
        MockHttpSession s = newUser();
        long id = save(s, GOOD_BUILD);
        send(s, put("/api/me/builds/" + id), GOOD_BUILD).andExpect(status().isOk());            // no change: nothing logged
        String upgraded = GOOD_BUILD.replace(GPU, "d2fa0e60-8fa4-4703-a741-ced72bac4e74")       // RTX 4090
                .replace("\"ram\": [\"" + RAM + "\"]", "\"ram\": [\"" + RAM + "\", \"" + RAM + "\"]")
                .replace("Gaming PC", "Gaming PC (upgraded)");
        send(s, put("/api/me/builds/" + id), upgraded).andExpect(status().isOk());
        send(s, get("/api/me/builds/" + id + "/history"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].change", contains("renamed", "added", "replaced", "created")))
                .andExpect(jsonPath("$[2].slot").value("gpu"))
                .andExpect(jsonPath("$[2].oldPart.name").value("ASUS Dual GeForce RTX 4070 12GB GDDR6X"))
                .andExpect(jsonPath("$[2].newPart.partId").value("d2fa0e60-8fa4-4703-a741-ced72bac4e74"))
                .andExpect(jsonPath("$[2].summary").value(
                        "Graphics card: Asus ROG STRIX GAMING OC GeForce RTX 4090 24GB GDDR6X Black replaced ASUS Dual GeForce RTX 4070 12GB GDDR6X"))
                .andExpect(jsonPath("$[1].summary").value("RAM: added ADATA XPG ARMAX DDR5-6000 32 (2x16GB) CL30 Black"))
                .andExpect(jsonPath("$[0].summary").value("Renamed from \u201cGaming PC\u201d to \u201cGaming PC (upgraded)\u201d"))
                .andExpect(jsonPath("$[3].summary").value("Saved as \u201cGaming PC\u201d"))
                .andExpect(jsonPath("$[3].changedAt").isNotEmpty());
        MockHttpSession priya = newUser();
        send(priya, get("/api/me/builds/" + id + "/history"), null).andExpect(status().isNotFound());
    }

    @Test
    void upgrades_forASavedBuild() throws Exception {
        MockHttpSession s = newUser();
        long id = save(s, GOOD_BUILD.replace("\"gpu\": \"" + GPU + "\", ", ""));
        send(s, get("/api/me/builds/" + id + "/upgrades").param("app", "Microsoft Flight Simulator 2024")
                        .param("target", "recommended"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[1].slot").value("gpu"))
                .andExpect(jsonPath("$.parts[1].upgradeNeeded").value(true))
                .andExpect(jsonPath("$.parts[1].options[0].action").value("add"));
        send(s, get("/api/me/builds/" + id + "/upgrades").param("app", "Blender").param("target", "best"), null)
                .andExpect(status().isBadRequest());
        send(newUser(), get("/api/me/builds/" + id + "/upgrades").param("app", "Blender"), null)
                .andExpect(status().isNotFound());
    }

    @Test
    void history_recordsARemovedPart() throws Exception {
        MockHttpSession s = newUser();
        long id = save(s, GOOD_BUILD);
        String noCard = GOOD_BUILD.replace("\"gpu\": \"" + GPU + "\",", "");
        send(s, put("/api/me/builds/" + id), noCard).andExpect(status().isOk());
        send(s, get("/api/me/builds/" + id + "/history"), null)
                .andExpect(jsonPath("$[0].change").value("removed"))
                .andExpect(jsonPath("$[0].slot").value("gpu"))
                .andExpect(jsonPath("$[0].newPart").doesNotExist())
                .andExpect(jsonPath("$[0].summary").value("Graphics card: removed ASUS Dual GeForce RTX 4070 12GB GDDR6X"));
    }
}
