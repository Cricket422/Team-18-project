package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.service.HardwareEntryFixtures;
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

import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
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
 * Hardware submissions through the whole app (in-memory). The catalogue is spied on so a test can pretend the
 * pipeline has imported a model. Every test uses its own model names.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class AdminHardwareEndpointsTest {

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

    /** A complete, valid laptop with this model name. */
    private static String laptop(String model) {
        return HardwareEntryFixtures.VALID_LAPTOP
                .replace("Latitude 7490 (i5-8350U, 16 GB, 256 GB)", model);
    }

    private static long id(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("^\\{\"submissionId\":(\\d+).*", "$1"));
    }

    private static String unique(String name) {
        return name + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    // ------------------------------------------------------------ access

    @Test
    void adminsOnly() throws Exception {
        mvc.perform(get("/api/admin/hardware")).andExpect(status().isUnauthorized());
        MockHttpSession sam = (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"sam@example.com\", \"password\": \"demo-password\"}"))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
        mvc.perform(get("/api/admin/hardware").session(sam)).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ drafts and approval

    @Test
    void anIncompleteDraft_isSaved_withItsIssues_andCantBeApproved() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Half-finished laptop");
        long id = id(send(admin, post("/api/admin/hardware"), "{\"model\": \"%s\", \"year\": 2019}".formatted(model))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.entry.year").value(2019))
                .andExpect(jsonPath("$.issues.length()", greaterThan(5)))
                .andExpect(jsonPath("$.issues[*].field", hasItem("cpuComponentId"))));

        send(admin, post("/api/admin/hardware/" + id + "/approve"), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.issues[*].field", hasItem("features")));
        mvc.perform(get("/api/admin/hardware/" + id).session(admin)).andExpect(jsonPath("$.status").value("draft"));
    }

    @Test
    void aCompleteEntry_canBeApproved_andEditingSendsItBackToDraft() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Latitude 7490");
        long id = id(send(admin, post("/api/admin/hardware"), laptop(model))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.issues", hasSize(0))));

        send(admin, post("/api/admin/hardware/" + id + "/approve"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"))
                .andExpect(jsonPath("$.approvedBy.displayName").value("Site admin"));

        send(admin, put("/api/admin/hardware/" + id), laptop(model).replace("\"ramGb\": 16", "\"ramGb\": 8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.approvedBy").doesNotExist())
                .andExpect(jsonPath("$.entry.ramGb").value(8));

        mvc.perform(get("/api/admin/audit").param("submissionId", String.valueOf(id)).session(admin))
                .andExpect(jsonPath("$.items[*].action", hasItem("hardware_create")))
                .andExpect(jsonPath("$.items[*].action", hasItem("hardware_approve")))
                .andExpect(jsonPath("$.items[0].details").value("'" + model + "', back to draft"));
    }

    @Test
    void duplicateModels_are409_andBadBodies_400() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Twin");
        send(admin, post("/api/admin/hardware"), laptop(model)).andExpect(status().isCreated());
        send(admin, post("/api/admin/hardware"), laptop(model.toUpperCase())).andExpect(status().isConflict());
        send(admin, post("/api/admin/hardware"), "{\"year\": 2019}").andExpect(status().isBadRequest());
        send(admin, post("/api/admin/hardware"), "{\"model\": \"" + "x".repeat(200) + "\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_byStatus_and404s() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Listed");
        long id = id(send(admin, post("/api/admin/hardware"), laptop(model)));
        mvc.perform(get("/api/admin/hardware").param("status", "draft").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].model", hasItem(model)))
                .andExpect(jsonPath("$.items[?(@.submissionId == %d)].issueCount".formatted(id)).value(0));
        mvc.perform(get("/api/admin/hardware").param("status", "approved").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].model", not(hasItem(model))));
        mvc.perform(get("/api/admin/hardware").param("status", "lost").session(admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/hardware/999999").session(admin)).andExpect(status().isNotFound());
        send(admin, post("/api/admin/hardware/999999/approve"), null).andExpect(status().isNotFound());
    }

    @Test
    void delete_removesDraftsAndApprovedEntries() throws Exception {
        MockHttpSession admin = admin();
        long id = id(send(admin, post("/api/admin/hardware"), laptop(unique("Deletable"))));
        send(admin, delete("/api/admin/hardware/" + id), null).andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/hardware/" + id).session(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/audit").param("submissionId", String.valueOf(id)).session(admin))
                .andExpect(jsonPath("$.items[0].action").value("hardware_delete"));   // the log keeps the history
    }

    // ------------------------------------------------------------ export and import

    @Test
    void export_hasApprovedEntries_withPartNames_inThePipelinesFormat() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Exported");
        long id = id(send(admin, post("/api/admin/hardware"), laptop(model)));
        long draft = id(send(admin, post("/api/admin/hardware"), laptop(unique("Not approved"))));
        send(admin, post("/api/admin/hardware/" + id + "/approve"), null).andExpect(status().isOk());

        mvc.perform(get("/api/admin/hardware/export").session(admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", startsWith("attachment; filename=\"approved-")))
                .andExpect(jsonPath("$.formatVersion").value(1))
                .andExpect(jsonPath("$.exportedBy").value("admin@example.ac.uk"))
                .andExpect(jsonPath("$.submissions[?(@.submissionId == %d)].cpuName".formatted(id))
                        .value("Intel Core i5-8350U @ 1.70GHz"))
                .andExpect(jsonPath("$.submissions[?(@.submissionId == %d)].entry.model".formatted(id)).value(model))
                .andExpect(jsonPath("$.submissions[*].submissionId", not(hasItem((int) draft))));
    }

    @Test
    void onceThePipelineHasTheModel_theEntryShowsAsImported_andIsLocked() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Imported");
        long id = id(send(admin, post("/api/admin/hardware"), laptop(model)));
        send(admin, post("/api/admin/hardware/" + id + "/approve"), null).andExpect(status().isOk());

        doReturn(Optional.of("C111")).when(catalogue).findComputerIdByModel(model);   // as if the pipeline added it

        mvc.perform(get("/api/admin/hardware/" + id).session(admin))
                .andExpect(jsonPath("$.status").value("imported"))
                .andExpect(jsonPath("$.computerId").value("C111"))
                .andExpect(jsonPath("$.importedAt").isNotEmpty())
                .andExpect(jsonPath("$.issues", hasSize(0)));
        send(admin, put("/api/admin/hardware/" + id), laptop(model)).andExpect(status().isConflict());
        send(admin, delete("/api/admin/hardware/" + id), null).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/hardware/export").session(admin))
                .andExpect(jsonPath("$.submissions[*].submissionId", not(hasItem((int) id))));
    }

    @Test
    void options_listTheCodes() throws Exception {
        mvc.perform(get("/api/admin/hardware/options").session(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formFactors", hasSize(2)))
                .andExpect(jsonPath("$.ramUpgrades.2D").value("Two desktop DIMM slots"))
                .andExpect(jsonPath("$.wifi", hasItem("Wi-Fi 6E")));
    }

    // ------------------------------------------------------------ edge cases

    @Test
    void approvingTwice_changesNothing_andIsLoggedOnce() throws Exception {
        MockHttpSession admin = admin();
        long id = id(send(admin, post("/api/admin/hardware"), laptop(unique("Approved twice"))));
        String first = send(admin, post("/api/admin/hardware/" + id + "/approve"), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String approvedAt = first.replaceAll(".*\"approvedAt\":\"([^\"]+)\".*", "$1");

        send(admin, post("/api/admin/hardware/" + id + "/approve"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"))
                .andExpect(jsonPath("$.approvedAt").value(approvedAt));
        mvc.perform(get("/api/admin/audit").param("submissionId", String.valueOf(id)).session(admin))
                .andExpect(jsonPath("$.items[?(@.action == 'hardware_approve')]", hasSize(1)));
    }

    @Test
    void changingOrDeletingAnEntryThatDoesntExist_is404() throws Exception {
        MockHttpSession admin = admin();
        send(admin, put("/api/admin/hardware/999999"), laptop(unique("Nowhere"))).andExpect(status().isNotFound());
        send(admin, delete("/api/admin/hardware/999999"), null).andExpect(status().isNotFound());
    }

    @Test
    void export_skipsApprovedEntriesThatNoLongerPass_andSaysWhy() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Stale");
        long id = id(send(admin, post("/api/admin/hardware"), laptop(model)));
        send(admin, post("/api/admin/hardware/" + id + "/approve"), null).andExpect(status().isOk());

        // since approval, a data release dropped the CPU it names
        doReturn(Optional.empty()).when(components).findComponent("cpu-i5-8350u");

        mvc.perform(get("/api/admin/hardware/export").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissions[*].submissionId", not(hasItem((int) id))))
                .andExpect(jsonPath("$.skipped[?(@.submissionId == %d)].model".formatted(id)).value(model))
                .andExpect(jsonPath("$.skipped[?(@.submissionId == %d)].issues[0].field".formatted(id))
                        .value("cpuComponentId"));
        mvc.perform(get("/api/admin/audit").param("limit", "1").session(admin))           // the newest entry
                .andExpect(jsonPath("$.items[0].action").value("hardware_export"))
                .andExpect(jsonPath("$.items[0].details", containsString("skipped")));
    }

    @Test
    void theList_showsNoIssuesForImportedEntries() throws Exception {
        MockHttpSession admin = admin();
        String model = unique("Imported list");
        long id = id(send(admin, post("/api/admin/hardware"), laptop(model)));
        send(admin, post("/api/admin/hardware/" + id + "/approve"), null).andExpect(status().isOk());
        doReturn(Optional.of("C112")).when(catalogue).findComputerIdByModel(model);

        mvc.perform(get("/api/admin/hardware").param("status", "imported").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[?(@.submissionId == %d)].issueCount".formatted(id)).value(0))
                .andExpect(jsonPath("$.items[?(@.submissionId == %d)].computerId".formatted(id)).value("C112"));
    }
}
