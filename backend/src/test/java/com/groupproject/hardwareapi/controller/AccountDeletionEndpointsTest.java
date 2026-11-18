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
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Deactivating and deleting accounts (UK GDPR erasure) through the whole app (in-memory): by the user, by an admin,
 * and the admin privacy check on feedback from deleted accounts. Only accounts each test registers are changed.
 */
@SpringBootTest(properties = "api.feedback.max-per-hour=1000")
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class AccountDeletionEndpointsTest {

    private static final String PASSWORD = "a long enough password";
    private static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";
    private static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";

    @Autowired
    private MockMvc mvc;

    private record Account(String email, long id, MockHttpSession session) { }

    private Account register(String name) throws Exception {
        String email = name.toLowerCase().replace(' ', '.') + "-" + UUID.randomUUID() + "@example.com";
        var result = mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s", "displayName": "%s"}""".formatted(email, PASSWORD, name)))
                .andExpect(status().isCreated()).andReturn();
        long id = Long.parseLong(result.getResponse().getContentAsString().replaceAll(".*\"userId\":(\\d+).*", "$1"));
        return new Account(email, id, (MockHttpSession) result.getRequest().getSession(false));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)));
    }

    private MockHttpSession admin() throws Exception {
        return (MockHttpSession) login("admin@example.ac.uk", "demo-password").andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession s, MockHttpServletRequestBuilder req, String json) throws Exception {
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        req = req.with(csrf());
        return mvc.perform(s == null ? req : req.session(s));
    }

    private static long id(ResultActions result, String field) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("^\\{\"" + field + "\":(\\d+).*", "$1").trim());
    }

    /** Saves one of everything for the account, and sends feedback with personal details in it. Returns its ID. */
    private long saveThingsAndSendFeedback(Account a, String message) throws Exception {
        send(a.session(), post("/api/me/computers"), "{\"computerId\": \"C063\", \"nickname\": \"My laptop\"}")
                .andExpect(status().isCreated());
        send(a.session(), post("/api/me/apps"), "{\"appName\": \"Blender\"}").andExpect(status().isCreated());
        send(a.session(), post("/api/me/builds"), "{\"name\": \"My PC\", \"cpu\": \"" + CPU + "\"}")
                .andExpect(status().isCreated());
        send(a.session(), post("/api/me/wishlist"), "{\"partId\": \"" + GPU + "\"}").andExpect(status().isCreated());
        return id(send(a.session(), post("/api/feedback"), """
                {"category": "incorrect_result", "subject": "Wrong verdict", "message": "%s", "computerId": "C063"}"""
                .formatted(message)).andExpect(status().isCreated()), "feedbackId");
    }

    private ResultActions closeMe(Account a, String json) throws Exception {
        return send(a.session(), delete("/api/me"), json);
    }

    // ------------------------------------------------------------ DELETE /api/me

    @Test
    void deactivate_keepsTheData_andAnAdminCanReactivate() throws Exception {
        Account sam = register("Sam Deactivate");
        saveThingsAndSendFeedback(sam, "Fine");
        closeMe(sam, "{\"password\": \"" + PASSWORD + "\"}").andExpect(status().isNoContent());

        MockHttpSession admin = admin();
        mvc.perform(get("/api/admin/users/" + sam.id()).session(admin))
                .andExpect(jsonPath("$.account.active").value(false))
                .andExpect(jsonPath("$.account.deleted").value(false))
                .andExpect(jsonPath("$.account.deactivatedByUser").value(true))
                .andExpect(jsonPath("$.account.email").value(sam.email()))
                .andExpect(jsonPath("$.savedComputers").value(1))
                .andExpect(jsonPath("$.savedApps").value(1))
                .andExpect(jsonPath("$.feedbackSent").value(1));
        send(admin, post("/api/admin/users/" + sam.id() + "/reactivate"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.deactivatedByUser").value(false));
        login(sam.email(), PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.reactivated").value(false));
    }

    @Test
    void aSuspendedAccount_cantReactivateItselfByLoggingIn() throws Exception {
        Account sam = register("Sam Suspended");
        MockHttpSession admin = admin();
        send(admin, post("/api/admin/users/" + sam.id() + "/suspend"), "{\"reason\": \"spam\"}")
                .andExpect(status().isOk());
        login(sam.email(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));
    }

    @Test
    void anAdminSuspendingADeactivatedAccount_stopsItReactivatingItself() throws Exception {
        Account sam = register("Sam Locked");
        closeMe(sam, "{\"password\": \"" + PASSWORD + "\"}").andExpect(status().isNoContent());
        MockHttpSession admin = admin();
        send(admin, post("/api/admin/users/" + sam.id() + "/suspend"), "{\"reason\": \"abuse reports\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.deactivatedByUser").value(false))
                .andExpect(jsonPath("$.history[0].action").value("suspend"));
        login(sam.email(), PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void aDeletedAccount_cantComeBackByLoggingIn() throws Exception {
        Account sam = register("Sam Gone");
        closeMe(sam, "{\"password\": \"" + PASSWORD + "\", \"permanent\": true}").andExpect(status().isNoContent());
        login(sam.email(), PASSWORD).andExpect(status().isUnauthorized());
        login("deleted-" + sam.id() + "@deleted.invalid", PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void deletePermanently_removesPersonalData_andKeepsFeedbackAnonymously() throws Exception {
        Account sam = register("Sam Erase");
        long feedbackId = saveThingsAndSendFeedback(sam,
                "I am Sam Erase, call me on 07700 900123 or email " + sam.email() + ". Blender crashes.");

        closeMe(sam, "{\"password\": \"" + PASSWORD + "\", \"permanent\": true}").andExpect(status().isNoContent());

        mvc.perform(get("/api/me").session(sam.session())).andExpect(status().isUnauthorized());   // logged out
        login(sam.email(), PASSWORD).andExpect(status().isUnauthorized());                        // and can't log in

        MockHttpSession admin = admin();
        mvc.perform(get("/api/admin/users/" + sam.id()).session(admin))
                .andExpect(jsonPath("$.account.deleted").value(true))
                .andExpect(jsonPath("$.account.active").value(false))
                .andExpect(jsonPath("$.account.email").value("deleted-" + sam.id() + "@deleted.invalid"))
                .andExpect(jsonPath("$.account.displayName").value("Deleted user"))
                .andExpect(jsonPath("$.savedComputers").value(0))
                .andExpect(jsonPath("$.savedApps").value(0))
                .andExpect(jsonPath("$.feedbackSent").value(0));
        mvc.perform(get("/api/admin/feedback/" + feedbackId).session(admin))
                .andExpect(jsonPath("$.sender.userId").doesNotExist())
                .andExpect(jsonPath("$.sender.email").doesNotExist())
                .andExpect(jsonPath("$.subject").value("Wrong verdict"))
                .andExpect(jsonPath("$.message")
                        .value("I am [name removed], call me on [phone removed] or email [email removed]. Blender crashes."))
                .andExpect(jsonPath("$.computerId").value("C063"))
                .andExpect(jsonPath("$.privacyCheckNeeded").value(true));
        mvc.perform(get("/api/admin/feedback").param("privacyCheck", "needed").param("limit", "100").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].feedbackId", hasItem((int) feedbackId)));

        // the email is free again: registering with it gives a brand new, empty account
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"%s\", \"displayName\": \"Sam\"}"
                                .formatted(sam.email(), PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId", not((int) sam.id())));
    }

    @Test
    void deletePermanently_wrongPassword_is400_andNothingIsDeleted() throws Exception {
        Account sam = register("Sam Keep");
        saveThingsAndSendFeedback(sam, "Fine");
        closeMe(sam, "{\"password\": \"wrong password\", \"permanent\": true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));
        mvc.perform(get("/api/me/computers").session(sam.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void deletePermanently_needsCsrf() throws Exception {
        Account sam = register("Sam Csrf");
        mvc.perform(delete("/api/me").session(sam.session()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\": \"" + PASSWORD + "\", \"permanent\": true}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/me").session(sam.session())).andExpect(status().isOk());
    }

    // ------------------------------------------------------------ DELETE /api/admin/users/{id}

    @Test
    void adminDelete_erasesTheAccount_andLogsItByIdOnly() throws Exception {
        Account priya = register("Priya Request");
        saveThingsAndSendFeedback(priya, "Hello");
        MockHttpSession admin = admin();
        send(admin, patch("/api/admin/users/" + priya.id()), "{\"displayName\": \"Priya Requested\"}")
                .andExpect(status().isOk());

        send(admin, delete("/api/admin/users/" + priya.id()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.deleted").value(true))
                .andExpect(jsonPath("$.account.displayName").value("Deleted user"))
                .andExpect(jsonPath("$.savedComputers").value(0))
                .andExpect(jsonPath("$.history[0].action").value("account_delete"))
                .andExpect(jsonPath("$.history[0].target.userId").value(priya.id()))
                .andExpect(jsonPath("$.history[0].details").value(
                        "deleted on request: 2 saved computers/apps, 1 builds, 1 wishlist items removed; "
                                + "1 feedback reports anonymised"))
                .andExpect(jsonPath("$.history[1].action").value("account_edit"))
                .andExpect(jsonPath("$.history[1].details").value("[removed: account deleted]"));

        mvc.perform(get("/api/me").session(priya.session())).andExpect(status().isUnauthorized());
        login(priya.email(), PASSWORD).andExpect(status().isUnauthorized());

        // again: nothing more happens, and no second log entry
        send(admin, delete("/api/admin/users/" + priya.id()), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(2));
    }

    @Test
    void aDeletedAccount_cantBeChangedAnyMore() throws Exception {
        Account gone = register("Gone Soon");
        MockHttpSession admin = admin();
        send(admin, delete("/api/admin/users/" + gone.id()), null).andExpect(status().isOk());

        send(admin, post("/api/admin/users/" + gone.id() + "/reactivate"), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This account has been deleted, so it can't be changed."));
        send(admin, patch("/api/admin/users/" + gone.id()), "{\"email\": \"back@example.com\"}")
                .andExpect(status().isConflict());
        send(admin, post("/api/admin/users/" + gone.id() + "/password-reset"), null).andExpect(status().isConflict());
    }

    @Test
    void adminDelete_rules() throws Exception {
        MockHttpSession admin = admin();
        send(admin, delete("/api/admin/users/1"), null).andExpect(status().isConflict());           // yourself
        send(admin, delete("/api/admin/users/999999"), null).andExpect(status().isNotFound());
        Account other = register("Other Admin");
        send(admin, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                "/api/admin/users/" + other.id() + "/role"), "{\"role\": \"admin\"}").andExpect(status().isOk());
        send(admin, delete("/api/admin/users/" + other.id()), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Other Admin is an admin. Remove their admin role first."));

        Account plain = register("Plain User");
        Account target = register("Target User");
        send(plain.session(), delete("/api/admin/users/" + target.id()), null).andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/users/" + target.id()).session(admin)).andExpect(status().isForbidden()); // no CSRF
        mvc.perform(get("/api/me").session(target.session())).andExpect(status().isOk());
    }

    // ------------------------------------------------------------ the admin privacy check

    @Test
    void privacyCheck_adminBlanksWhatsLeft_andMarksItChecked() throws Exception {
        Account sam = register("Sam Check");
        long feedbackId = saveThingsAndSendFeedback(sam, "My neighbour Gordon says it works");
        MockHttpSession admin = admin();
        send(admin, post("/api/admin/feedback/" + feedbackId + "/comments"), "{\"body\": \"Thanks Sam, and Gordon!\"}")
                .andExpect(status().isCreated());
        send(sam.session(), delete("/api/me"), "{\"password\": \"" + PASSWORD + "\", \"permanent\": true}")
                .andExpect(status().isNoContent());

        // the automatic blanking can't know Gordon's name, so an admin edits it out
        String body = send(admin, patch("/api/admin/feedback/" + feedbackId),
                        "{\"message\": \"My neighbour [name removed] says it works\", \"privacyChecked\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("My neighbour [name removed] says it works"))
                .andExpect(jsonPath("$.privacyCheckNeeded").value(false))
                .andExpect(jsonPath("$.comments[0].body").value("Thanks [name removed], and Gordon!"))
                .andReturn().getResponse().getContentAsString();
        long commentId = Long.parseLong(body.replaceAll(".*\"comments\":\\[\\{\"commentId\":(\\d+).*", "$1"));

        send(admin, patch("/api/admin/feedback/" + feedbackId + "/comments/" + commentId),
                        "{\"body\": \"Thanks [name removed], and [name removed]!\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments[0].body").value("Thanks [name removed], and [name removed]!"));

        mvc.perform(get("/api/admin/feedback").param("privacyCheck", "needed").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].feedbackId", not(hasItem((int) feedbackId))));
    }

    @Test
    void privacyCheck_badRequests() throws Exception {
        Account sam = register("Sam Bad");
        long feedbackId = saveThingsAndSendFeedback(sam, "Fine");
        MockHttpSession admin = admin();
        send(admin, patch("/api/admin/feedback/" + feedbackId), "{\"subject\": \"  x \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("subject"));
        send(admin, patch("/api/admin/feedback/" + feedbackId), "{}").andExpect(status().isBadRequest());
        send(admin, patch("/api/admin/feedback/" + feedbackId + "/comments/999999"), "{\"body\": \"x\"}")
                .andExpect(status().isNotFound());
        send(admin, patch("/api/admin/feedback/" + feedbackId + "/comments/1"), "{\"body\": \"  \"}")
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/feedback").param("privacyCheck", "yes").session(admin))
                .andExpect(status().isBadRequest());
        send(sam.session(), patch("/api/admin/feedback/" + feedbackId), "{\"privacyChecked\": true}")
                .andExpect(status().isForbidden());
    }
}
