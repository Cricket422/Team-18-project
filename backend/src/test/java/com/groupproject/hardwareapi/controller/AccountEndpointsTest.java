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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Managing your own account: change the display name and password, and close the account. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class AccountEndpointsTest {

    private static final String PASSWORD = "a long enough password";
    private static final String NEW_PASSWORD = "an even longer password";

    @Autowired
    private MockMvc mvc;

    /** Registers a new account and returns its logged-in session. */
    private MockHttpSession newAccount(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s", "displayName": "Sam"}""".formatted(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getRequest().getSession(false);
    }

    private static String newEmail() {
        return "me-" + UUID.randomUUID() + "@example.com";
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    private ResultActions changePassword(MockHttpSession session, String current, String next) throws Exception {
        return mvc.perform(post("/api/me/password").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"currentPassword": "%s", "newPassword": "%s"}""".formatted(current, next)));
    }

    private ResultActions close(MockHttpSession session, String password) throws Exception {
        return mvc.perform(delete("/api/me").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"password": "%s"}""".formatted(password)));
    }

    // ------------------------------------------------------------ PATCH /api/me

    @Test
    void updateDisplayName() throws Exception {
        MockHttpSession session = newAccount(newEmail());
        mvc.perform(patch("/api/me").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"  Samuel  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Samuel"));
        mvc.perform(get("/api/me").session(session)).andExpect(jsonPath("$.displayName").value("Samuel"));
    }

    @Test
    void updateDisplayName_invalid_is400() throws Exception {
        MockHttpSession session = newAccount(newEmail());
        mvc.perform(patch("/api/me").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("displayName"));
    }

    @Test
    void accountChanges_needLoginAndCsrf() throws Exception {
        mvc.perform(patch("/api/me").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"X\"}"))
                .andExpect(status().isUnauthorized());
        MockHttpSession session = newAccount(newEmail());
        mvc.perform(patch("/api/me").session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"X\"}"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ POST /api/me/password

    @Test
    void changePassword_thenOnlyTheNewOneWorks() throws Exception {
        String email = newEmail();
        MockHttpSession session = newAccount(email);
        String idBefore = session.getId();

        changePassword(session, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        assertThat(session.getId()).isNotEqualTo(idBefore);                     // new session ID
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk()); // still logged in
        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void changePassword_wrongCurrentPassword_is400_andNothingChanges() throws Exception {
        String email = newEmail();
        MockHttpSession session = newAccount(email);
        changePassword(session, "not my password", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currentPassword"))
                .andExpect(jsonPath("$.errors[0].message").value("is incorrect"));
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void changePassword_newPasswordBreaksTheRules_is400() throws Exception {
        MockHttpSession session = newAccount(newEmail());
        changePassword(session, PASSWORD, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        changePassword(session, PASSWORD, PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must be different from the current password"));
        changePassword(session, PASSWORD, "é".repeat(40))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("is too long (at most 72 bytes)"));
    }

    // ------------------------------------------------------------ DELETE /api/me

    @Test
    void close_logsOut_andLoggingInAgainWithTheRightPassword_reactivates() throws Exception {
        String email = newEmail();
        MockHttpSession session = newAccount(email);
        MockHttpSession phone = (MockHttpSession) login(email, PASSWORD).andReturn().getRequest().getSession(false);

        close(session, PASSWORD).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());

        // a wrong password doesn't reactivate it, and the answer doesn't say the account exists
        login(email, "not my password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));

        MockHttpSession back = (MockHttpSession) login(email, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.reactivated").value(true))
                .andReturn().getRequest().getSession(false);
        mvc.perform(get("/api/me").session(back))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactivated").value(false));
        // logins from before deactivating stay ended
        mvc.perform(get("/api/me").session(phone)).andExpect(status().isUnauthorized());
        login(email, PASSWORD).andExpect(jsonPath("$.reactivated").value(false));   // a normal login now
    }

    @Test
    void close_wrongPassword_is400_andTheAccountStaysOpen() throws Exception {
        MockHttpSession session = newAccount(newEmail());
        close(session, "not my password")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void closedAccount_isLoggedOutEverywhere() throws Exception {
        String email = newEmail();
        MockHttpSession laptop = newAccount(email);
        MockHttpSession phone = (MockHttpSession) login(email, PASSWORD).andReturn().getRequest().getSession(false);

        close(laptop, PASSWORD).andExpect(status().isNoContent());

        // the other session still has a login cookie, but the account is closed
        mvc.perform(get("/api/me").session(phone)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/me").with(csrf()).session(phone).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\": \"Still here?\"}"))
                .andExpect(status().isUnauthorized());
    }
}
