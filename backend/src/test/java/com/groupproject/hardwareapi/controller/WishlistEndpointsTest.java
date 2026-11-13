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
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "My wishlist" through the whole app (in-memory), with parts from sample-pc-parts.json. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class WishlistEndpointsTest {

    static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";          // AMD Ryzen 7 7800X3D (AM5)
    static final String BOARD = "578fa78a-0ece-4592-ac81-d9bfbf4ace8e";        // AM5, DDR5
    static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";          // RTX 4070
    static final String RTX_4090 = "d2fa0e60-8fa4-4703-a741-ced72bac4e74";
    static final String HDD = "6dd0af31-deb3-4af5-9f94-a234c4426f95";
    static final String INTEL_BOARD = "000deb7d-a2c6-4134-9d33-ffc0508cb277";

    @Autowired
    private MockMvc mvc;

    private MockHttpSession newUser() throws Exception {
        return login("wishlist-" + UUID.randomUUID() + "@example.com", true);
    }

    private MockHttpSession login(String email, boolean register) throws Exception {
        String body = register
                ? "{\"email\": \"%s\", \"password\": \"a long enough password\", \"displayName\": \"T\"}".formatted(email)
                : "{\"email\": \"%s\", \"password\": \"demo-password\"}".formatted(email);
        return (MockHttpSession) mvc.perform(post(register ? "/api/auth/register" : "/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(register ? status().isCreated() : status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession s, MockHttpServletRequestBuilder req, String json) throws Exception {
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(req.with(csrf()).session(s));
    }

    private long add(MockHttpSession s, String partId, String note) throws Exception {
        String json = note == null ? "{\"partId\": \"%s\"}".formatted(partId)
                : "{\"partId\": \"%s\", \"note\": \"%s\"}".formatted(partId, note);
        String body = send(s, post("/api/me/wishlist"), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("^\\{\"itemId\":(\\d+).*", "$1").trim());
    }

    private long saveBuild(MockHttpSession s, String json) throws Exception {
        String body = send(s, post("/api/me/builds"), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("^\\{\"buildId\":(\\d+).*", "$1").trim());
    }

    @Test
    void needsALogin() throws Exception {
        mvc.perform(get("/api/me/wishlist")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/me/wishlist").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"partId\": \"" + GPU + "\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void add_thenList_newestFirst_withThePartAndNote() throws Exception {
        MockHttpSession s = newUser();
        send(s, get("/api/me/wishlist"), null).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        send(s, post("/api/me/wishlist"), "{\"partId\": \"" + GPU + "\", \"note\": \"  wait for a sale  \"}")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.itemId").isNumber())
                .andExpect(jsonPath("$.part.partId").value(GPU))
                .andExpect(jsonPath("$.part.partType").value("gpu"))
                .andExpect(jsonPath("$.part.name").value("ASUS Dual GeForce RTX 4070 12GB GDDR6X"))
                .andExpect(jsonPath("$.note").value("wait for a sale"))
                .andExpect(jsonPath("$.retired").value(false))
                .andExpect(jsonPath("$.fit").value(nullValue()))
                .andExpect(jsonPath("$.addedAt").isNotEmpty());
        add(s, HDD, null);
        send(s, get("/api/me/wishlist"), null)
                .andExpect(jsonPath("$[*].part.partId", contains(HDD, GPU)))
                .andExpect(jsonPath("$[0].note").value(nullValue()))
                .andExpect(jsonPath("$[0].part.capacityGb").isNumber());   // each type's own fields
    }

    @Test
    void addingAPartTwice_returnsTheSameItem() throws Exception {
        MockHttpSession s = newUser();
        long id = add(s, GPU, "first");
        send(s, post("/api/me/wishlist"), "{\"partId\": \"" + GPU.toUpperCase() + "\", \"note\": \"second\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemId").value(id))
                .andExpect(jsonPath("$.note").value("first"));
        send(s, get("/api/me/wishlist"), null).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void badInput_is400_namingTheField() throws Exception {
        MockHttpSession s = newUser();
        send(s, post("/api/me/wishlist"), "{\"partId\": \"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("partId"))
                .andExpect(jsonPath("$.errors[0].message", org.hamcrest.Matchers.startsWith("no PC part with ID")));
        send(s, post("/api/me/wishlist"), "{\"partId\": \"not-a-part\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("partId"));
        send(s, post("/api/me/wishlist"), "{\"partId\": \"  \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("partId")));
        send(s, post("/api/me/wishlist"), "{\"partId\": \"" + GPU + "\", \"note\": \"" + "x".repeat(201) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("note")));
        send(s, get("/api/me/wishlist"), null).andExpect(jsonPath("$", empty()));
    }

    @Test
    void note_canBeChangedAndCleared() throws Exception {
        MockHttpSession s = newUser();
        long id = add(s, GPU, "old");
        send(s, patch("/api/me/wishlist/" + id), "{\"note\": \" for the gaming build \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value("for the gaming build"))
                .andExpect(jsonPath("$.part.partId").value(GPU));
        send(s, patch("/api/me/wishlist/" + id), "{\"note\": \"   \"}").andExpect(jsonPath("$.note").value(nullValue()));
        send(s, patch("/api/me/wishlist/" + id), "{\"note\": \"again\"}").andExpect(jsonPath("$.note").value("again"));
        send(s, patch("/api/me/wishlist/" + id), "{}").andExpect(jsonPath("$.note").value(nullValue()));
        send(s, patch("/api/me/wishlist/" + id), "{\"note\": \"" + "x".repeat(201) + "\"}")
                .andExpect(status().isBadRequest());
        send(s, patch("/api/me/wishlist/999999"), "{\"note\": \"x\"}").andExpect(status().isNotFound());
    }

    @Test
    void remove_is204_thenGone() throws Exception {
        MockHttpSession s = newUser();
        long id = add(s, GPU, null);
        send(s, delete("/api/me/wishlist/" + id), null).andExpect(status().isNoContent());
        send(s, get("/api/me/wishlist"), null).andExpect(jsonPath("$", empty()));
        send(s, delete("/api/me/wishlist/" + id), null).andExpect(status().isNotFound());
    }

    @Test
    void usersOnlyReachTheirOwnItems() throws Exception {
        MockHttpSession sam = newUser();
        MockHttpSession priya = newUser();
        long id = add(sam, GPU, "mine");
        send(priya, get("/api/me/wishlist"), null).andExpect(jsonPath("$", empty()));
        send(priya, patch("/api/me/wishlist/" + id), "{\"note\": \"taken\"}").andExpect(status().isNotFound());
        send(priya, delete("/api/me/wishlist/" + id), null).andExpect(status().isNotFound());
        send(sam, get("/api/me/wishlist"), null).andExpect(jsonPath("$[0].note").value("mine"));
    }

    @Test
    void fitsMyBuild_checksEachPartAsIfItTookItsSlot() throws Exception {
        MockHttpSession s = newUser();
        long build = saveBuild(s, """
                {"name": "AM5 start", "cpu": "%s", "motherboard": "%s", "gpu": "%s"}""".formatted(CPU, BOARD, GPU));
        add(s, INTEL_BOARD, null);
        add(s, RTX_4090, null);
        add(s, HDD, null);
        send(s, get("/api/me/wishlist?build=" + build), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].part.partId", contains(HDD, RTX_4090, INTEL_BOARD)))
                // a drive: nothing in that slot yet
                .andExpect(jsonPath("$[0].fit.buildId").value(build))
                .andExpect(jsonPath("$[0].fit.buildName").value("AM5 start"))
                .andExpect(jsonPath("$[0].fit.action").value("add"))
                .andExpect(jsonPath("$[0].fit.replaces", empty()))
                // a graphics card: would replace the RTX 4070
                .andExpect(jsonPath("$[1].fit.action").value("replace"))
                .andExpect(jsonPath("$[1].fit.replaces", contains("ASUS Dual GeForce RTX 4070 12GB GDDR6X")))
                // an Intel board with an AM5 CPU: won't work, and says why
                .andExpect(jsonPath("$[2].fit.action").value("replace"))
                .andExpect(jsonPath("$[2].fit.verdict").value("won't work"))
                .andExpect(jsonPath("$[2].fit.checks[?(@.check == 'cpu_socket')].status", contains("problem")));
        send(s, get("/api/me/wishlist"), null).andExpect(jsonPath("$[0].fit").value(nullValue()));
        // a part the build already has
        add(s, GPU, null);
        send(s, get("/api/me/wishlist?build=" + build), null)
                .andExpect(jsonPath("$[0].part.partId").value(GPU))
                .andExpect(jsonPath("$[0].fit.action").value("in build"))
                .andExpect(jsonPath("$[0].fit.replaces", empty()));
    }

    @Test
    void fitsMyBuild_onlyForYourOwnBuild() throws Exception {
        MockHttpSession sam = newUser();
        MockHttpSession priya = newUser();
        long build = saveBuild(sam, "{\"name\": \"Mine\", \"cpu\": \"" + CPU + "\"}");
        add(priya, GPU, null);
        send(priya, get("/api/me/wishlist?build=" + build), null).andExpect(status().isNotFound());
        send(sam, get("/api/me/wishlist?build=999999"), null).andExpect(status().isNotFound());
        send(sam, get("/api/me/wishlist?build=abc"), null).andExpect(status().isBadRequest());
    }

    @Test
    void demoUserSam_hasAWishlist() throws Exception {
        MockHttpSession sam = login("sam@example.com", false);
        send(sam, get("/api/me/wishlist"), null)
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].part.name").value("Fractal Design Meshify C ATX Mid Tower Black"))
                .andExpect(jsonPath("$[2].note").value("If it ever goes on sale"));
    }
}
