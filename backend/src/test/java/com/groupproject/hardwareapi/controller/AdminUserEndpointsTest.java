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
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Admins managing accounts, through the whole app (in-memory). Only accounts registered by each test are changed,
 * so the demo accounts other tests use stay as they are.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class AdminUserEndpointsTest {

    private static final long DEMO_ADMIN_ID = 1;
    private static final String PASSWORD = "a long enough password";

    @Autowired
    private MockMvc mvc;

    /** A newly registered account: its email, ID and logged-in session. */
    private record Account(String email, long id, MockHttpSession session) { }

    private Account register(String name) throws Exception {
        String email = name.toLowerCase() + "-" + UUID.randomUUID() + "@example.com";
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

    private MockHttpSession session(ResultActions login) throws Exception {
        return (MockHttpSession) login.andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private MockHttpSession admin() throws Exception {
        return session(login("admin@example.ac.uk", "demo-password"));
    }

    private ResultActions send(MockHttpSession s, MockHttpServletRequestBuilder req, String json) throws Exception {
        if (json != null) {
            req = req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(req.with(csrf()).session(s));
    }

    // ------------------------------------------------------------ access

    @Test
    void loggedOut_is401_andOrdinaryUsers_are403() throws Exception {
        mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users").session(register("Plain").session())).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/audit").session(register("Plain").session())).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ reading

    @Test
    void list_search_andFilters() throws Exception {
        Account zed = register("Zedediah");
        MockHttpSession admin = admin();
        mvc.perform(get("/api/admin/users").param("q", "ZEDEDIAH").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].userId").value(zed.id()))
                .andExpect(jsonPath("$.items[0].email").value(zed.email()))
                .andExpect(jsonPath("$.items[0].passwordHash").doesNotExist());
        mvc.perform(get("/api/admin/users").param("role", "admin").param("limit", "100").session(admin))
                .andExpect(jsonPath("$.items[*].role", not(hasItem("user"))));
        mvc.perform(get("/api/admin/users").param("status", "gone").session(admin)).andExpect(status().isBadRequest());
    }

    @Test
    void detail_countsWhatTheyHaveSavedAndSent() throws Exception {
        mvc.perform(get("/api/admin/users/2").session(admin()))     // demo user Sam
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.displayName").value("Sam"))
                .andExpect(jsonPath("$.savedComputers").value(2))
                .andExpect(jsonPath("$.savedApps").value(5))
                .andExpect(jsonPath("$.feedbackSent").value(1));
        mvc.perform(get("/api/admin/users/999999").session(admin())).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------ suspend and reactivate

    @Test
    void suspend_endsTheirLogin_blocksLoggingIn_andIsAudited() throws Exception {
        Account target = register("Spammer");
        MockHttpSession admin = admin();
        send(admin, post("/api/admin/users/" + target.id() + "/suspend"), "{\"reason\": \"Flooding feedback\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.active").value(false))
                .andExpect(jsonPath("$.history[0].action").value("suspend"))
                .andExpect(jsonPath("$.history[0].details").value("reason: Flooding feedback"))
                .andExpect(jsonPath("$.history[0].admin.userId").value(DEMO_ADMIN_ID));

        mvc.perform(get("/api/me").session(target.session())).andExpect(status().isUnauthorized());
        login(target.email(), PASSWORD).andExpect(status().isUnauthorized());

        send(admin, post("/api/admin/users/" + target.id() + "/reactivate"), null)
                .andExpect(jsonPath("$.account.active").value(true))
                .andExpect(jsonPath("$.history[0].action").value("reactivate"));
        login(target.email(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void suspend_withoutABody_isFine() throws Exception {
        Account target = register("NoReason");
        send(admin(), post("/api/admin/users/" + target.id() + "/suspend"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.active").value(false));
    }

    // ------------------------------------------------------------ the rules

    @Test
    void nothingCanBeDoneToYourOwnAccount() throws Exception {
        MockHttpSession admin = admin();
        send(admin, post("/api/admin/users/" + DEMO_ADMIN_ID + "/suspend"), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("You can't do this to your own account. Use your account settings instead."));
        send(admin, put("/api/admin/users/" + DEMO_ADMIN_ID + "/role"), "{\"role\": \"user\"}")
                .andExpect(status().isConflict());
        send(admin, post("/api/admin/users/" + DEMO_ADMIN_ID + "/password-reset"), null)
                .andExpect(status().isConflict());
    }

    @Test
    void anotherAdmin_canOnlyBeDemoted() throws Exception {
        Account other = register("Deputy");
        MockHttpSession admin = admin();
        send(admin, put("/api/admin/users/" + other.id() + "/role"), "{\"role\": \"admin\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.role").value("admin"))
                .andExpect(jsonPath("$.history[0].details").value("role user -> admin"));

        String message = "Deputy is an admin. Remove their admin role first.";
        send(admin, post("/api/admin/users/" + other.id() + "/suspend"), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(message));
        send(admin, post("/api/admin/users/" + other.id() + "/password-reset"), null).andExpect(status().isConflict());
        send(admin, patch("/api/admin/users/" + other.id()), "{\"email\": \"mine@example.com\"}").andExpect(status().isConflict());

        send(admin, put("/api/admin/users/" + other.id() + "/role"), "{\"role\": \"user\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.role").value("user"));
        send(admin, post("/api/admin/users/" + other.id() + "/suspend"), null).andExpect(status().isOk());
    }

    @Test
    void roleChanges_endLogins_soTheNewRoleAppliesStraightAway() throws Exception {
        Account deputy = register("Promoted");
        MockHttpSession admin = admin();
        send(admin, put("/api/admin/users/" + deputy.id() + "/role"), "{\"role\": \"admin\"}").andExpect(status().isOk());

        mvc.perform(get("/api/me").session(deputy.session())).andExpect(status().isUnauthorized());   // old login ended
        MockHttpSession asAdmin = session(login(deputy.email(), PASSWORD));
        mvc.perform(get("/api/admin/users").session(asAdmin)).andExpect(status().isOk());

        send(admin, put("/api/admin/users/" + deputy.id() + "/role"), "{\"role\": \"user\"}").andExpect(status().isOk());
        mvc.perform(get("/api/admin/users").session(asAdmin)).andExpect(status().isUnauthorized());   // demoted: out
    }

    // ------------------------------------------------------------ password reset

    @Test
    void passwordReset_givesATemporaryPassword_thatMustBeChanged() throws Exception {
        Account locked = register("Forgetful");
        String body = send(admin(), post("/api/admin/users/" + locked.id() + "/password-reset"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andExpect(jsonPath("$.temporaryPassword", matchesPattern("[A-Za-z2-9]{4}(-[A-Za-z2-9]{4}){3}")))
                .andReturn().getResponse().getContentAsString();
        String temporary = body.replaceAll(".*\"temporaryPassword\":\"([^\"]+)\".*", "$1");

        mvc.perform(get("/api/me").session(locked.session())).andExpect(status().isUnauthorized());  // logged out
        login(locked.email(), PASSWORD).andExpect(status().isUnauthorized());                         // old password gone

        MockHttpSession s = session(login(locked.email(), temporary).andExpect(jsonPath("$.mustChangePassword").value(true)));
        mvc.perform(get("/api/me").session(s)).andExpect(status().isOk());
        mvc.perform(get("/api/me/computers").session(s))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true));

        send(s, post("/api/me/password"), """
                {"currentPassword": "%s", "newPassword": "my brand new password"}""".formatted(temporary))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me/computers").session(s)).andExpect(status().isOk());
        mvc.perform(get("/api/me").session(s)).andExpect(jsonPath("$.mustChangePassword").value(false));

        mvc.perform(get("/api/admin/audit").param("userId", String.valueOf(locked.id())).session(admin()))
                .andExpect(jsonPath("$.items[0].action").value("password_reset"))
                .andExpect(jsonPath("$.items[0].details").value("temporary password set"));
    }

    @Test
    void changingYourOwnPassword_logsOutYourOtherBrowsers() throws Exception {
        Account sam = register("TwoLaptops");
        MockHttpSession otherBrowser = session(login(sam.email(), PASSWORD));
        send(sam.session(), post("/api/me/password"), """
                {"currentPassword": "%s", "newPassword": "a different password"}""".formatted(PASSWORD))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me").session(sam.session())).andExpect(status().isOk());       // this browser stays in
        mvc.perform(get("/api/me").session(otherBrowser)).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------ editing

    @Test
    void edit_nameAndEmail_isAudited_andEmailsStayUnique() throws Exception {
        Account typo = register("Jhon");
        Account taken = register("Taken");
        MockHttpSession admin = admin();
        String newEmail = "john-" + UUID.randomUUID() + "@example.com";
        send(admin, patch("/api/admin/users/" + typo.id()), """
                {"displayName": "John", "email": " %s "}""".formatted(newEmail.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.displayName").value("John"))
                .andExpect(jsonPath("$.account.email").value(newEmail))
                .andExpect(jsonPath("$.history[0].action").value("account_edit"));
        login(newEmail, PASSWORD).andExpect(status().isOk());

        send(admin, patch("/api/admin/users/" + typo.id()), "{\"email\": \"%s\"}".formatted(taken.email()))
                .andExpect(status().isConflict());
        send(admin, patch("/api/admin/users/" + typo.id()), "{}").andExpect(status().isBadRequest());
        send(admin, patch("/api/admin/users/" + typo.id()), "{\"email\": \"not an email\"}").andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------ audit log

    @Test
    void auditLog_filtersByAccountAndAdmin() throws Exception {
        Account a = register("AuditA");
        MockHttpSession admin = admin();
        send(admin, post("/api/admin/users/" + a.id() + "/suspend"), null).andExpect(status().isOk());
        mvc.perform(get("/api/admin/audit").param("userId", String.valueOf(a.id())).session(admin))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].target.userId").value(a.id()))
                .andExpect(jsonPath("$.items[0].admin.displayName").value("Site admin"));
        mvc.perform(get("/api/admin/audit").param("adminId", String.valueOf(DEMO_ADMIN_ID)).param("limit", "100")
                        .session(admin))
                .andExpect(jsonPath("$.items[*].target.userId", hasItem((int) a.id())));
        mvc.perform(get("/api/admin/audit").param("limit", "0").session(admin)).andExpect(status().isBadRequest());
    }

    @Test
    void roleChanges_theRulesAroundThem() throws Exception {
        MockHttpSession admin = admin();
        Account sam = register("Rolerules");
        // already a user: nothing changes, and nothing is logged
        send(admin, put("/api/admin/users/" + sam.id() + "/role"), "{\"role\": \"user\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(0));
        // a suspended account can't be made an admin until it's reactivated
        send(admin, post("/api/admin/users/" + sam.id() + "/suspend"), null).andExpect(status().isOk());
        send(admin, put("/api/admin/users/" + sam.id() + "/role"), "{\"role\": \"admin\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Reactivate this account before making it an admin"));
    }
}
