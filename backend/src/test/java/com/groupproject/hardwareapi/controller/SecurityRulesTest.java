package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The access rules in SecurityConfig: what stays public, what needs a login or the admin role, CSRF, and that
 * security errors come back as JSON like the rest of the API. These tests ask for pages that don't exist, so a request
 * that gets past security ends in 404, which is how they tell "allowed" from "blocked".
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class SecurityRulesTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    // ------------------------------------------------------------ public

    @Test
    void catalogueEndpoints_stayPublic() throws Exception {
        mvc.perform(get("/api/applications")).andExpect(status().isOk());
        mvc.perform(get("/api/components").param("q", "rtx 3060")).andExpect(status().isOk());
        mvc.perform(get("/api/pc-parts").param("type", "cpu")).andExpect(status().isOk());
        mvc.perform(get("/test.html")).andExpect(status().isOk());
    }

    @Test
    void readOnlyPosts_needNoLoginOrCsrfToken() throws Exception {
        mvc.perform(post("/api/recommendations/by-software").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apps\": [\"Microsoft Word\"]}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());   // past security: no CPU, so a 400 rather than a 403
        mvc.perform(post("/api/pc-builds/upgrades").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------ logged in / admin

    @Test
    void myAccount_needsLogin_andSaysSoInJson() throws Exception {
        mvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("You need to log in to do that"));
        mvc.perform(get("/api/me/computers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/wishlist")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void myAccount_loggedIn_getsPastSecurity() throws Exception {
        mvc.perform(get("/api/me/no-such-page")).andExpect(status().isNotFound());   // allowed through, then 404
    }

    @Test
    void admin_loggedOut_is401() throws Exception {
        mvc.perform(get("/api/admin/feedback")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void admin_asOrdinaryUser_is403() throws Exception {
        mvc.perform(get("/api/admin/feedback"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("You don't have permission to do that"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_asAdmin_getsPastSecurity() throws Exception {
        mvc.perform(get("/api/admin/no-such-page")).andExpect(status().isNotFound());   // allowed through, then 404
    }

    // ------------------------------------------------------------ CSRF

    @Test
    void csrfToken_isHandedOut() throws Exception {
        // (In a real browser it's also set as the XSRF-TOKEN cookie; MockMvc's test setup keeps it in the session instead.)
        mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.token", not(emptyString())));
    }

    @Test
    @WithMockUser
    void changingRequests_withoutCsrfToken_are403() throws Exception {
        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Missing or invalid CSRF token. Get one from GET /api/auth/csrf"));
    }

    @Test
    @WithMockUser
    void logout_withCsrfToken_is204() throws Exception {
        mvc.perform(post("/api/auth/logout").with(csrf())).andExpect(status().isNoContent());
    }

    // ------------------------------------------------------------ CORS and passwords

    @Test
    void cors_allowsCookiesAndTheCsrfHeader_fromTheWebsite() throws Exception {
        mvc.perform(options("/api/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PATCH")
                        .header("Access-Control-Request-Headers", "content-type, x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void passwords_areHashedWithBcrypt_andSalted() {
        String first = passwordEncoder.encode("correct horse battery staple");
        String second = passwordEncoder.encode("correct horse battery staple");
        assertThat(first).startsWith("$2a$").isNotEqualTo(second);
        assertThat(passwordEncoder.matches("correct horse battery staple", first)).isTrue();
        assertThat(passwordEncoder.matches("wrong password", first)).isFalse();
    }
}
