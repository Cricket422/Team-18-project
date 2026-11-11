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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The admin feedback queue through the whole app (in-memory, with the demo accounts). Each test sends its own
 * report, so the tests don't depend on each other's changes.
 */
@SpringBootTest(properties = "api.feedback.max-per-hour=1000")
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class AdminFeedbackEndpointsTest {

    private static final long DEMO_ADMIN_ID = 1;

    @Autowired
    private MockMvc mvc;

    private MockHttpSession logIn(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"demo-password\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private MockHttpSession admin() throws Exception {
        return logIn("admin@example.ac.uk");
    }

    private MockHttpSession register() throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "a long enough password", "displayName": "Reporter"}"""
                                .formatted("r-" + UUID.randomUUID() + "@example.com")))
                .andExpect(status().isCreated())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession s, MockHttpServletRequestBuilder req, String json) throws Exception {
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(s == null ? req.with(csrf()) : req.with(csrf()).session(s));
    }

    /** Sends a report as this user (or logged out) and returns its ID. */
    private long report(MockHttpSession sender, String subject) throws Exception {
        String body = send(sender, post("/api/feedback"), """
                {"category": "data_error", "subject": "%s", "message": "Details", "computerId": "C063",
                 "appName": "Steam", "os": "Windows", "contactEmail": "anon@example.org"}""".formatted(subject))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"feedbackId\":(\\d+).*", "$1"));
    }

    // ------------------------------------------------------------ who can use it

    @Test
    void loggedOut_is401_andOrdinaryUsers_are403() throws Exception {
        mvc.perform(get("/api/admin/feedback")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/feedback").session(logIn("sam@example.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("You don't have permission to do that"));
    }

    @Test
    void changes_needTheCsrfToken() throws Exception {
        long id = report(null, "CSRF check");
        mvc.perform(patch("/api/admin/feedback/" + id).session(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"resolved\"}"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ the queue

    @Test
    void queue_showsOpenReports_withSenderAndCounts() throws Exception {
        long id = report(null, "Queue check " + UUID.randomUUID());
        mvc.perform(get("/api/admin/feedback").param("limit", "100").session(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.limit").value(100))
                .andExpect(jsonPath("$.items[?(@.feedbackId == %d)].sender.email".formatted(id)).value("anon@example.org"))
                .andExpect(jsonPath("$.items[?(@.feedbackId == %d)].appName".formatted(id)).value("Steam"))
                .andExpect(jsonPath("$.items[?(@.feedbackId == %d)].commentCount".formatted(id)).value(0))
                .andExpect(jsonPath("$.items[*].status", not(hasItem("resolved"))));
    }

    @Test
    void queue_filters() throws Exception {
        MockHttpSession admin = admin();
        long id = report(null, "Filter check");
        send(admin, patch("/api/admin/feedback/" + id), "{\"status\": \"dismissed\", \"priority\": \"low\"}")
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/feedback").param("status", "dismissed").param("priority", "low").session(admin))
                .andExpect(jsonPath("$.items[*].feedbackId", hasItem((int) id)));
        mvc.perform(get("/api/admin/feedback").param("status", "open").session(admin))
                .andExpect(jsonPath("$.items[*].feedbackId", not(hasItem((int) id))));
        mvc.perform(get("/api/admin/feedback").param("status", "all").param("category", "data_error")
                        .param("assignee", "none").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].feedbackId", hasItem((int) id)));
    }

    @Test
    void queue_badParameters_are400() throws Exception {
        MockHttpSession admin = admin();
        mvc.perform(get("/api/admin/feedback").param("status", "closed").session(admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/feedback").param("priority", "urgent").session(admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/feedback").param("assignee", "bob").session(admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/feedback").param("limit", "500").session(admin)).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------ one report

    @Test
    void detail_showsEverything_includingInternalNotes() throws Exception {
        mvc.perform(get("/api/admin/feedback/1").session(admin()))   // the demo report from Sam
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sender.displayName").value("Sam"))
                .andExpect(jsonPath("$.sender.email").value("sam@example.com"))
                .andExpect(jsonPath("$.assignedTo.displayName").value("Site admin"))
                .andExpect(jsonPath("$.priority").value("high"))
                .andExpect(jsonPath("$.comments", hasSize(2)))
                .andExpect(jsonPath("$.comments[0].internal").value(true))
                .andExpect(jsonPath("$.comments[0].author.displayName").value("Site admin"));
        mvc.perform(get("/api/admin/feedback/999999").session(admin())).andExpect(status().isNotFound());
    }

    @Test
    void resolving_setsResolvedAt_andTheSenderSeesTheNewStatus() throws Exception {
        MockHttpSession sender = register();
        long id = report(sender, "Resolve me");
        send(admin(), patch("/api/admin/feedback/" + id), "{\"status\": \"resolved\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("resolved"))
                .andExpect(jsonPath("$.priority").value("normal"))      // unchanged
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        mvc.perform(get("/api/me/feedback/" + id).session(sender))
                .andExpect(jsonPath("$.status").value("resolved"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        send(admin(), patch("/api/admin/feedback/" + id), "{\"status\": \"in_review\"}")
                .andExpect(jsonPath("$.resolvedAt").value(nullValue()));
    }

    @Test
    void update_badBody_is400() throws Exception {
        long id = report(null, "Bad update");
        send(admin(), patch("/api/admin/feedback/" + id), "{}").andExpect(status().isBadRequest());
        send(admin(), patch("/api/admin/feedback/" + id), "{\"status\": \"closed\"}").andExpect(status().isBadRequest());
        send(admin(), patch("/api/admin/feedback/999999"), "{\"status\": \"resolved\"}").andExpect(status().isNotFound());
    }

    @Test
    void assign_onlyToActiveAdmins_andUnassign() throws Exception {
        MockHttpSession admin = admin();
        long id = report(null, "Assign me");
        send(admin, put("/api/admin/feedback/" + id + "/assignee"), "{\"adminId\": " + DEMO_ADMIN_ID + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo.userId").value(DEMO_ADMIN_ID));
        mvc.perform(get("/api/admin/feedback").param("assignee", "me").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].feedbackId", hasItem((int) id)));

        send(admin, put("/api/admin/feedback/" + id + "/assignee"), "{\"adminId\": 2}")   // Sam isn't an admin
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("adminId"));
        send(admin, put("/api/admin/feedback/" + id + "/assignee"), "{\"adminId\": 999999}")
                .andExpect(status().isBadRequest());

        send(admin, delete("/api/admin/feedback/" + id + "/assignee"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo").value(nullValue()));
    }

    @Test
    void replies_reachTheSender_butInternalNotesDont() throws Exception {
        MockHttpSession sender = register();
        long id = report(sender, "Reply to me");
        MockHttpSession admin = admin();
        send(admin, post("/api/admin/feedback/" + id + "/comments"),
                "{\"body\": \"Checked the spec sheet: you're right.\", \"internal\": true}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comments", hasSize(1)));
        send(admin, post("/api/admin/feedback/" + id + "/comments"), "{\"body\": \"  Thanks, fixed now.  \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comments", hasSize(2)))
                .andExpect(jsonPath("$.comments[1].body").value("Thanks, fixed now."))
                .andExpect(jsonPath("$.comments[1].internal").value(false));

        mvc.perform(get("/api/me/feedback/" + id).session(sender))
                .andExpect(jsonPath("$.replies", hasSize(1)))
                .andExpect(jsonPath("$.replies[0].body").value("Thanks, fixed now."))
                .andExpect(jsonPath("$.replies[0].from").value("Site admin"));

        send(admin, post("/api/admin/feedback/" + id + "/comments"), "{\"body\": \"   \"}")
                .andExpect(status().isBadRequest());
        send(admin, post("/api/admin/feedback/999999/comments"), "{\"body\": \"Hello\"}")
                .andExpect(status().isNotFound());
    }

    @Test
    void assigningAReportThatDoesntExist_is404() throws Exception {
        MockHttpSession admin = admin();
        mvc.perform(put("/api/admin/feedback/999999/assignee").with(csrf()).session(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"adminId\": 1}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/admin/feedback/999999/assignee").with(csrf()).session(admin))
                .andExpect(status().isNotFound());
    }
}
