package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Register, log in, "who am I" and log out, through the whole app with the in-memory accounts.
 * The app (and its accounts) is shared between tests, so each test registers its own email.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class AuthEndpointsTest {

    private static final String PASSWORD = "a long enough password";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserDao users;

    private static String newEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private static String registerJson(String email, String password, String displayName) {
        return """
                {"email": "%s", "password": "%s", "displayName": "%s"}""".formatted(email, password, displayName);
    }

    private ResultActions register(String email, String password, String displayName) throws Exception {
        return mvc.perform(post("/api/auth/register").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(registerJson(email, password, displayName)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    private static MockHttpSession sessionOf(MvcResult result) {
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    // ------------------------------------------------------------ register

    @Test
    void register_createsAccount_logsIn_andNeverReturnsThePassword() throws Exception {
        String email = newEmail();
        MvcResult result = register(email, PASSWORD, "Sam")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/me"))
                .andExpect(jsonPath("$.userId").isNumber())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.displayName").value("Sam"))
                .andExpect(jsonPath("$.role").value("user"))
                .andExpect(jsonPath("$.lastLoginAt", notNullValue()))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        mvc.perform(get("/api/me").session(sessionOf(result)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void register_storesABcryptHash_notThePassword() throws Exception {
        String email = newEmail();
        register(email, PASSWORD, "Sam").andExpect(status().isCreated());
        String stored = users.findByEmail(email).orElseThrow().passwordHash();
        assertThat(stored).startsWith("$2a$").doesNotContain(PASSWORD);
    }

    @Test
    void register_tidiesEmailAndName() throws Exception {
        String email = newEmail();
        register("  " + email.toUpperCase() + " ", PASSWORD, "  Sam  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.displayName").value("Sam"));
    }

    @Test
    void register_sameEmailTwice_is409_ignoringCase() throws Exception {
        String email = newEmail();
        register(email, PASSWORD, "Sam").andExpect(status().isCreated());
        register(email.toUpperCase(), PASSWORD, "Sam again")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An account with the email " + email + " already exists"));
    }

    @Test
    void register_invalidFields_are400_withEveryProblemListed() throws Exception {
        register("not-an-email", "short", "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("email")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("displayName")));
        register(newEmail(), PASSWORD, "x".repeat(61))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must be at most 60 characters"));
    }

    @Test
    void register_passwordOver72Bytes_is400() throws Exception {
        // 40 characters, but 80 bytes: BCrypt would silently ignore the end, so it's refused
        register(newEmail(), "é".repeat(40), "Sam")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value("is too long (at most 72 bytes)"));
    }

    @Test
    void register_withoutCsrfToken_is403() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(newEmail(), PASSWORD, "Sam")))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ login

    @Test
    void login_rightPassword_logsIn_andRecordsTheTime() throws Exception {
        String email = newEmail();
        register(email, PASSWORD, "Sam");
        MvcResult result = login(email.toUpperCase(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.lastLoginAt", notNullValue()))
                .andReturn();
        mvc.perform(get("/api/me").session(sessionOf(result)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Sam"));
    }

    @Test
    void login_wrongPassword_andUnknownEmail_getTheSameAnswer() throws Exception {
        String email = newEmail();
        register(email, PASSWORD, "Sam");
        login(email, "not the password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));
        login(newEmail(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));
    }

    @Test
    void login_givesTheSessionANewId() throws Exception {
        String email = newEmail();
        register(email, PASSWORD, "Sam");
        MockHttpSession before = new MockHttpSession();
        String idBefore = before.getId();
        MvcResult result = mvc.perform(post("/api/auth/login").with(csrf()).session(before)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(sessionOf(result).getId()).isNotEqualTo(idBefore);
    }

    @Test
    void login_missingFields_is400() throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("email")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")));
    }

    @Test
    void demoAccounts_canLogIn_andTheAdminHasTheAdminRole() throws Exception {
        login("admin@example.ac.uk", "demo-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("admin"));
        login("sam@example.com", "demo-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("user"));
    }

    // ------------------------------------------------------------ me and logout

    @Test
    void me_withoutLogin_is401() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.lastLoginAt").doesNotExist());
    }

    @Test
    void logout_endsTheSession() throws Exception {
        MockHttpSession session = sessionOf(register(newEmail(), PASSWORD, "Sam").andReturn());
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout").with(csrf()).session(session)).andExpect(status().isNoContent());

        mvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void me_showsOnlyYourOwnAccount() throws Exception {
        String samEmail = newEmail();
        String priyaEmail = newEmail();
        MockHttpSession sam = sessionOf(register(samEmail, PASSWORD, "Sam").andReturn());
        MockHttpSession priya = sessionOf(register(priyaEmail, PASSWORD, "Priya").andReturn());
        mvc.perform(get("/api/me").session(sam)).andExpect(jsonPath("$.email").value(samEmail));
        mvc.perform(get("/api/me").session(priya)).andExpect(jsonPath("$.email").value(priyaEmail));
        mvc.perform(get("/api/me").session(priya)).andExpect(jsonPath("$.createdAt", notNullValue()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }
}
