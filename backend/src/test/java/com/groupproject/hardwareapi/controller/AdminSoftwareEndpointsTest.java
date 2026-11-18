package com.groupproject.hardwareapi.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.model.AppRequirementRow;
import com.groupproject.hardwareapi.model.CatalogueApp;
import com.groupproject.hardwareapi.service.SoftwareEntryFixtures;
import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Software submissions through the whole app (in-memory). The catalogue is spied on so a test can pretend the
 * pipeline has imported an entry. New apps use their own names; each edit test edits a different sample app, because
 * an app can only have one open submission at a time.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class AdminSoftwareEndpointsTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    @MockitoSpyBean
    private CatalogueDao catalogue;

    @MockitoSpyBean
    private ComponentDao components;

    private MockHttpSession admin() throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"admin@example.ac.uk\", \"password\": \"demo-password\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession s, MockHttpServletRequestBuilder req, String json) throws Exception {
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(req.with(csrf()).session(s));
    }

    /** The complete, valid new app with this name. */
    private static String newApp(String name) {
        return SoftwareEntryFixtures.VALID_NEW_APP.replace("Paint Studio", name);
    }

    private static long id(ResultActions result) throws Exception {
        return body(result).get("submissionId").asLong();
    }

    private static JsonNode body(ResultActions result) throws Exception {
        return JSON.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static String unique(String name) {
        return name + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    /** The edit entry for a sample app, from the catalogue, with the Linux minimum RAM changed. */
    private String editWithMoreRam(MockHttpSession admin, int appId, int ramGb) throws Exception {
        ObjectNode entry = (ObjectNode) body(mvc.perform(get("/api/admin/software/current/" + appId).session(admin))
                .andExpect(status().isOk()));
        ObjectNode linux = (ObjectNode) entry.get("platforms").get(2);
        if (!linux.hasNonNull("minimum")) {
            linux.putObject("minimum");
        }
        ((ObjectNode) linux.get("minimum")).put("ramGb", ramGb);
        return JSON.writeValueAsString(entry);
    }

    // ------------------------------------------------------------ access

    @Test
    void adminsOnly() throws Exception {
        mvc.perform(get("/api/admin/software")).andExpect(status().isUnauthorized());
        MockHttpSession sam = (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"sam@example.com\", \"password\": \"demo-password\"}"))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
        mvc.perform(get("/api/admin/software").session(sam)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/software/current/53").session(sam)).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ new apps

    @Test
    void anIncompleteDraft_isSaved_withItsIssues_andCantBeApproved() throws Exception {
        MockHttpSession admin = admin();
        String name = unique("Half-finished app");
        long id = id(send(admin, post("/api/admin/software"),
                "{\"kind\": \"new\", \"appName\": \"%s\", \"category\": \"Office\"}".formatted(name))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.kind").value("new"))
                .andExpect(jsonPath("$.entry.category").value("Office"))
                .andExpect(jsonPath("$.issues[*].field", hasItem("platforms"))));

        send(admin, post("/api/admin/software/" + id + "/approve"), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.issues[*].field", hasItem("sourceUrl")));
    }

    @Test
    void aCompleteNewApp_canBeApproved_andShowsWhatThePipelineWillWrite() throws Exception {
        MockHttpSession admin = admin();
        String name = unique("Paint Studio");
        long id = id(send(admin, post("/api/admin/software"), newApp(name))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.issues", hasSize(0)))
                .andExpect(jsonPath("$.current").doesNotExist())
                .andExpect(jsonPath("$.preview[1].os").value("Windows"))
                .andExpect(jsonPath("$.preview[1].minCpu")
                        .value("Intel Core i5-8400 @ 2.80GHz or AMD Ryzen 5 2600, 4 cores"))
                .andExpect(jsonPath("$.preview[1].recGpu").value("GeForce RTX 2060, DirectX 12"))
                .andExpect(jsonPath("$.preview[2].osVersions").value("macOS 13 or later (Apple silicon only)")));

        send(admin, post("/api/admin/software/" + id + "/approve"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"))
                .andExpect(jsonPath("$.approvedBy.displayName").value("Site admin"));

        send(admin, put("/api/admin/software/" + id), newApp(name).replace("\"ramGb\": 16", "\"ramGb\": 12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.approvedBy").doesNotExist())
                .andExpect(jsonPath("$.entry.platforms[0].recommended.ramGb").value(12));

        mvc.perform(get("/api/admin/audit").param("submissionId", String.valueOf(id)).session(admin))
                .andExpect(jsonPath("$.items[*].action", hasItem("software_create")))
                .andExpect(jsonPath("$.items[*].action", hasItem("software_approve")))
                .andExpect(jsonPath("$.items[0].details").value("'" + name + "' (new app), back to draft"));
    }

    @Test
    void textIsTidied_whenSaved() throws Exception {
        MockHttpSession admin = admin();
        String name = unique("Tidy app");
        send(admin, post("/api/admin/software"), newApp(name).replace("\"appName\": \"" + name + "\"",
                        "\"appName\": \"  " + name + "  \"").replace("\"Any current browser\"", "\"   \""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entry.appName").value(name))
                .andExpect(jsonPath("$.entry.platforms[2].osVersions").doesNotExist());
    }

    @Test
    void oneOpenSubmissionPerApp_is409_andBadBodies_400() throws Exception {
        MockHttpSession admin = admin();
        String name = unique("Twin app");
        send(admin, post("/api/admin/software"), newApp(name)).andExpect(status().isCreated());
        send(admin, post("/api/admin/software"), newApp(name.toUpperCase())).andExpect(status().isConflict());
        send(admin, post("/api/admin/software"), "{\"appName\": \"No kind\"}").andExpect(status().isBadRequest());
        send(admin, post("/api/admin/software"), "{\"kind\": \"rename\", \"appName\": \"x\"}")
                .andExpect(status().isBadRequest());
        send(admin, post("/api/admin/software"), "{\"kind\": \"new\", \"appName\": \"" + "x".repeat(100) + "\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_byStatus_and404s() throws Exception {
        MockHttpSession admin = admin();
        String name = unique("Listed app");
        long id = id(send(admin, post("/api/admin/software"), newApp(name)));
        mvc.perform(get("/api/admin/software").param("status", "draft").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].appName", hasItem(name)))
                .andExpect(jsonPath("$.items[?(@.submissionId == %d)].issueCount".formatted(id)).value(0))
                .andExpect(jsonPath("$.items[?(@.submissionId == %d)].category".formatted(id)).value("Creative"));
        mvc.perform(get("/api/admin/software").param("status", "approved").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].appName", not(hasItem(name))));
        mvc.perform(get("/api/admin/software").param("status", "lost").session(admin))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/software/999999").session(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/software/current/99999").session(admin)).andExpect(status().isNotFound());
        send(admin, post("/api/admin/software/999999/approve"), null).andExpect(status().isNotFound());
        send(admin, put("/api/admin/software/999999"), newApp(unique("Nowhere"))).andExpect(status().isNotFound());
        send(admin, delete("/api/admin/software/999999"), null).andExpect(status().isNotFound());
    }

    @Test
    void delete_removesDraftsAndApprovedEntries() throws Exception {
        MockHttpSession admin = admin();
        long id = id(send(admin, post("/api/admin/software"), newApp(unique("Deletable app"))));
        send(admin, post("/api/admin/software/" + id + "/approve"), null).andExpect(status().isOk());
        send(admin, delete("/api/admin/software/" + id), null).andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/software/" + id).session(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/audit").param("submissionId", String.valueOf(id)).session(admin))
                .andExpect(jsonPath("$.items[0].action").value("software_delete"))
                .andExpect(jsonPath("$.items[0].details", containsString("(approved)")));
    }

    @Test
    void onceThePipelineHasTheApp_aNewAppShowsAsImported_withItsId_andIsLocked() throws Exception {
        MockHttpSession admin = admin();
        String name = unique("Imported app");
        long id = id(send(admin, post("/api/admin/software"), newApp(name)));
        send(admin, post("/api/admin/software/" + id + "/approve"), null).andExpect(status().isOk());

        doReturn(Optional.of(321)).when(catalogue).findAppIdByName(name);   // as if the pipeline added it

        mvc.perform(get("/api/admin/software/" + id).session(admin))
                .andExpect(jsonPath("$.status").value("imported"))
                .andExpect(jsonPath("$.appId").value(321))
                .andExpect(jsonPath("$.importedAt").isNotEmpty())
                .andExpect(jsonPath("$.issues", hasSize(0)));
        send(admin, put("/api/admin/software/" + id), newApp(name)).andExpect(status().isConflict());
        send(admin, delete("/api/admin/software/" + id), null).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/software/export").session(admin))
                .andExpect(jsonPath("$.submissions[*].submissionId", not(hasItem((int) id))));
        mvc.perform(get("/api/admin/software").param("status", "imported").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[?(@.submissionId == %d)].issueCount".formatted(id)).value(0));
    }

    // ------------------------------------------------------------ edits

    @Test
    void current_fillsInAnEdit_fromTheCatalogue() throws Exception {
        mvc.perform(get("/api/admin/software/current/53").session(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("edit"))
                .andExpect(jsonPath("$.appId").value(53))
                .andExpect(jsonPath("$.appName").value("Blender"))
                .andExpect(jsonPath("$.category").value("Creative"))
                .andExpect(jsonPath("$.platforms[0].os").value("Windows"))
                .andExpect(jsonPath("$.platforms[1].os").value("macOS"))
                .andExpect(jsonPath("$.platforms[2].os").value("Linux"))
                .andExpect(jsonPath("$.platforms[0].minimum.cpuText").value("4 cores with SSE4.2"))   // not parts
                .andExpect(jsonPath("$.platforms[0].recommended.cpuCores").value(8))               // "8 cores"
                .andExpect(jsonPath("$.platforms[0].recommended.cpuText").doesNotExist())
                .andExpect(jsonPath("$.platforms[1].osVersions").value("macOS 13+"))
                .andExpect(jsonPath("$.platforms[1].appleSiliconOnly").value(true))
                .andExpect(jsonPath("$.platforms[2].minimum.ramGb").value(8));
    }

    @Test
    void anEdit_isApproved_exported_andShowsAsImportedOnceTheCatalogueMatches() throws Exception {
        MockHttpSession admin = admin();
        String edit = editWithMoreRam(admin, 58, 1);     // Visual Studio Code (recommends 1 GB)
        JsonNode created = body(send(admin, post("/api/admin/software"), edit)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("edit"))
                .andExpect(jsonPath("$.appId").value(58))
                .andExpect(jsonPath("$.issues", hasSize(0)))
                .andExpect(jsonPath("$.current", hasSize(3)))
                .andExpect(jsonPath("$.preview[0].minRamGb").value(1)));
        long id = created.get("submissionId").asLong();
        send(admin, post("/api/admin/software/" + id + "/approve"), null).andExpect(status().isOk());

        // a second change to the same app has to wait
        send(admin, post("/api/admin/software"), editWithMoreRam(admin, 58, 6)).andExpect(status().isConflict());

        mvc.perform(get("/api/admin/software/export").session(admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", startsWith("attachment; filename=\"software-")))
                .andExpect(jsonPath("$.formatVersion").value(1))
                .andExpect(jsonPath("$.submissions[?(@.submissionId == %d)].kind".formatted(id)).value("edit"))
                .andExpect(jsonPath("$.submissions[?(@.submissionId == %d)].appId".formatted(id)).value(58));

        // the pipeline applies it: the catalogue's rows become the preview
        List<AppRequirementRow> rows = new ArrayList<>();
        for (JsonNode r : created.get("preview")) {
            rows.add(JSON.treeToValue(r, AppRequirementRow.class));
        }
        doReturn(Optional.of(new CatalogueApp(58, "Visual Studio Code", "Development", true, rows)))
                .when(catalogue).findApp(58);

        mvc.perform(get("/api/admin/software/" + id).session(admin))
                .andExpect(jsonPath("$.status").value("imported"))
                .andExpect(jsonPath("$.appId").value(58));
        // and the app is free for its next change
        send(admin, post("/api/admin/software"), editWithMoreRam(admin, 58, 6)).andExpect(status().isCreated());
    }

    @Test
    void anEditThatRenamesTheApp_cantBeApproved() throws Exception {
        MockHttpSession admin = admin();
        String edit = editWithMoreRam(admin, 65, 8).replace("\"Docker Desktop\"", "\"Docker\"");
        long id = id(send(admin, post("/api/admin/software"), edit).andExpect(status().isCreated()));
        send(admin, post("/api/admin/software/" + id + "/approve"), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.issues[0].field").value("appName"));
    }

    // ------------------------------------------------------------ export

    @Test
    void export_hasApprovedEntries_withPartNames_andSkipsOnesThatNoLongerPass() throws Exception {
        MockHttpSession admin = admin();
        String name = unique("Exported app");
        long id = id(send(admin, post("/api/admin/software"), newApp(name)));
        long draft = id(send(admin, post("/api/admin/software"), newApp(unique("Not approved app"))));
        send(admin, post("/api/admin/software/" + id + "/approve"), null).andExpect(status().isOk());
        String stale = unique("Stale app");
        long staleId = id(send(admin, post("/api/admin/software"),
                newApp(stale).replace("\"gpu-rtx-2060\"", "\"gpu-rtx-3060\"")));
        send(admin, post("/api/admin/software/" + staleId + "/approve"), null).andExpect(status().isOk());

        // since approval, a data release dropped a GPU the stale entry names
        doReturn(Optional.empty()).when(components).findComponent("gpu-rtx-3060");

        mvc.perform(get("/api/admin/software/export").session(admin))
                .andExpect(jsonPath("$.exportedBy").value("admin@example.ac.uk"))
                .andExpect(jsonPath("$.submissions[?(@.submissionId == %d)].partNames['cpu-i5-8400']".formatted(id))
                        .value("Intel Core i5-8400 @ 2.80GHz"))
                .andExpect(jsonPath("$.submissions[?(@.submissionId == %d)].entry.appName".formatted(id)).value(name))
                .andExpect(jsonPath("$.submissions[*].submissionId", not(hasItem((int) draft))))
                .andExpect(jsonPath("$.submissions[*].submissionId", not(hasItem((int) staleId))))
                .andExpect(jsonPath("$.skipped[?(@.submissionId == %d)].appName".formatted(staleId)).value(stale));
        mvc.perform(get("/api/admin/audit").param("limit", "1").session(admin))
                .andExpect(jsonPath("$.items[0].action").value("software_export"))
                .andExpect(jsonPath("$.items[0].details", containsString("skipped")));
    }

    @Test
    void options_listTheCodes() throws Exception {
        mvc.perform(get("/api/admin/software/options").session(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories", hasSize(19)))
                .andExpect(jsonPath("$.appTypes", hasItem("Game")))
                .andExpect(jsonPath("$.oses", hasSize(3)))
                .andExpect(jsonPath("$.availabilities", hasItem("Command line only")));
    }

    @Test
    void approvingTwice_changesNothing_andIsLoggedOnce() throws Exception {
        MockHttpSession admin = admin();
        long id = id(send(admin, post("/api/admin/software"), newApp(unique("Approved twice app"))));
        send(admin, post("/api/admin/software/" + id + "/approve"), null).andExpect(status().isOk());
        send(admin, post("/api/admin/software/" + id + "/approve"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"));
        mvc.perform(get("/api/admin/audit").param("submissionId", String.valueOf(id)).session(admin))
                .andExpect(jsonPath("$.items[?(@.action == 'software_approve')]", hasSize(1)));
    }
}
