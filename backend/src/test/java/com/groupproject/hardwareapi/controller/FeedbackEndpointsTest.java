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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sending feedback and following it up, through the whole app (in-memory, with the demo data). The hourly limit is
 * raised here so the tests don't trip it; FeedbackRateLimitTest checks the limit itself.
 */
@SpringBootTest(properties = "api.feedback.max-per-hour=1000")
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class FeedbackEndpointsTest {

    @Autowired
    private MockMvc mvc;

    private MockHttpSession register() throws Exception {
        String email = "feedback-" + UUID.randomUUID() + "@example.com";
        return (MockHttpSession) mvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "a long enough password", "displayName": "T"}""".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getRequest().getSession(false);
    }

    private MockHttpSession logInAsSam() throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"sam@example.com\", \"password\": \"demo-password\"}"))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession session, String json) throws Exception {
        var req = post("/api/feedback").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(session == null ? req : req.session(session));
    }

    private static final String VERDICT_REPORT = """
            {"category": "incorrect_result", "subject": "  Steam verdict looks wrong ", "message": "Runs fine.",
             "computerId": "c063", "appName": "Steam", "os": "Windows", "pageUrl": "http://localhost:5173/c/C063",
             "contactEmail": "ignored@example.com"}""";

    // ------------------------------------------------------------ sending

    @Test
    void loggedOut_canSend_withAContactEmail() throws Exception {
        send(null, """
                {"category": "missing_computer", "subject": "Please add the Latitude 7490",
                 "message": "Common refurbished model.", "contactEmail": " Visitor@Example.org "}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.feedbackId").isNumber())
                .andExpect(jsonPath("$.category").value("missing_computer"))
                .andExpect(jsonPath("$.status").value("new"))
                .andExpect(jsonPath("$.replies", hasSize(0)));
    }

    @Test
    void loggedIn_send_isLinkedToTheAccount_andListedUnderMyFeedback() throws Exception {
        MockHttpSession s = register();
        String body = send(s, VERDICT_REPORT)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subject").value("Steam verdict looks wrong"))   // trimmed
                .andExpect(jsonPath("$.computerId").value("C063"))
                .andExpect(jsonPath("$.appName").value("Steam"))
                .andExpect(jsonPath("$.os").value("Windows"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"feedbackId\":(\\d+).*", "$1"));

        mvc.perform(get("/api/me/feedback").session(s))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].feedbackId").value(id));
        mvc.perform(get("/api/me/feedback/" + id).session(s))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Runs fine."));
    }

    // Bug fixed (test plan T8-22, defect D-05): if the answer was lost and the user sent the report again, it was
    // stored twice. An identical report from the same account within 10 minutes now gives back the first one.
    @Test
    @RegressionTest
    void loggedIn_sameReportAgain_isStoredOnce_andAnswers200() throws Exception {
        MockHttpSession s = register();
        String report = """
                {"category": "website_bug", "subject": "Save button", "message": "Nothing happened."}""";
        String body = send(s, report).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"feedbackId\":(\\d+).*", "$1"));
        send(s, report).andExpect(status().isOk()).andExpect(jsonPath("$.feedbackId").value(id));
        // a different message is a new report
        send(s, """
                {"category": "website_bug", "subject": "Save button", "message": "Still nothing."}""")
                .andExpect(status().isCreated());
        mvc.perform(get("/api/me/feedback").session(s)).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void loggedOut_identicalReports_areBothStored() throws Exception {
        // logged-out senders can't be told apart, so two people sending the same words both count
        String report = """
                {"category": "suggestion", "subject": "Dark mode", "message": "Please add dark mode."}""";
        send(null, report).andExpect(status().isCreated());
        send(null, report).andExpect(status().isCreated());
    }

    @Test
    void responses_neverIncludeContactDetailsOrInternals() throws Exception {
        send(register(), VERDICT_REPORT)
                .andExpect(jsonPath("$.contactEmail").doesNotExist())
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.assignedAdminId").doesNotExist())
                .andExpect(jsonPath("$.priority").doesNotExist());
    }

    @Test
    void badInput_is400_withTheField() throws Exception {
        send(null, "{\"category\": \"rant\", \"subject\": \"Hi\", \"message\": \"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(3)));            // category, subject too short, message
        send(null, """
                {"category": "other", "subject": "Hello there", "message": "x", "computerId": "C999"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("computerId"));
        send(null, """
                {"category": "other", "subject": "Hello there", "message": "x", "appName": "Not An App"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("appName"));
        send(null, """
                {"category": "other", "subject": "Hello there", "message": "x", "os": "Windows"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("os"));
        send(null, """
                {"category": "other", "subject": "Hello there", "message": "x", "contactEmail": "not-an-email"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("contactEmail"));
    }

    @Test
    void sending_needsTheCsrfToken() throws Exception {
        mvc.perform(post("/api/feedback").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"other\", \"subject\": \"Hello\", \"message\": \"x\"}"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ following up

    @Test
    void myFeedback_needsALogin() throws Exception {
        mvc.perform(get("/api/me/feedback")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/feedback/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void sendersSeeAdminReplies_butNeverInternalNotes() throws Exception {
        MockHttpSession sam = logInAsSam();
        mvc.perform(get("/api/me/feedback").session(sam))
                .andExpect(jsonPath("$[0].subject").value("Flight Simulator verdict looks wrong"))
                .andExpect(jsonPath("$[0].appName").value("Microsoft Flight Simulator 2024"))
                .andExpect(jsonPath("$[0].replies", hasSize(1)))
                .andExpect(jsonPath("$[0].replies[0].from").value("Site admin"))
                .andExpect(jsonPath("$[0].replies[0].body").value(
                        "Thanks – the result assumes the original graphics. We are looking at adding upgrades."));
    }

    @Test
    void someoneElsesFeedback_is404() throws Exception {
        long samsReport = 1;   // the demo report
        mvc.perform(get("/api/me/feedback/" + samsReport).session(register()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/me/feedback/999999").session(register()))
                .andExpect(status().isNotFound());
    }

    @Test
    void anonymousFeedback_isNotListedForAnyone() throws Exception {
        MockHttpSession s = register();
        send(null, "{\"category\": \"other\", \"subject\": \"Anonymous one\", \"message\": \"x\"}")
                .andExpect(status().isCreated());
        mvc.perform(get("/api/me/feedback").session(s)).andExpect(jsonPath("$", hasSize(0)));
    }
}
