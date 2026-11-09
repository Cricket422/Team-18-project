package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The hourly feedback limit, with it set to 2 so the third report from the same address is refused. */
@SpringBootTest(properties = "api.feedback.max-per-hour=2")
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class FeedbackRateLimitTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void thirdReportInAnHour_is429() throws Exception {
        for (int i = 0; i < 3; i++) {
            var result = mvc.perform(post("/api/feedback").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"category\": \"other\", \"subject\": \"Report " + i + "\", \"message\": \"x\"}"));
            if (i < 2) {
                result.andExpect(status().isCreated());
            } else {
                result.andExpect(status().isTooManyRequests())
                      .andExpect(jsonPath("$.detail").value(
                              "You've sent a lot of feedback recently. Please try again later."));
            }
        }
    }
}
