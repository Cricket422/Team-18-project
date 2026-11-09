package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The new hardware-search filters and GET /api/computers/{id}, through the whole app (in-memory). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class HardwareFilterEndpointsTest {

    @Autowired
    private MockMvc mvc;

    private ResultActions byHardware(String json) throws Exception {
        return mvc.perform(post("/api/recommendations/by-hardware").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void newFilters_work_andResultsCarryTheSpecs() throws Exception {
        byHardware("""
                {"formFactors": ["laptop"], "minDisplayIn": 15, "minBatteryWh": 80,
                 "ports": ["ethernet", "hdmi"], "minWifi": "Wi-Fi 6E", "minBluetooth": 5.3, "limit": 10}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].computerId").value("C007"))
                .andExpect(jsonPath("$[0].storageGb").value(1000.0))
                .andExpect(jsonPath("$[0].features.displayIn").value(16.0))
                .andExpect(jsonPath("$[0].features.ports.ethernet").value(1))
                .andExpect(jsonPath("$[0].features.wifi").value("Wi-Fi 7"))
                .andExpect(jsonPath("$[1].computerId").value("C022"));
    }

    @Test
    void oldStyleRequests_stillWork_andNowIncludeSpecs() throws Exception {
        byHardware("{\"oses\": [\"Windows\"], \"formFactors\": [\"laptop\"], \"minRamGb\": 16}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].computerId").value("C007"))
                .andExpect(jsonPath("$[0].ramUpgrade").exists())
                .andExpect(jsonPath("$[0].features.ports.usbC").value(2));
    }

    @Test
    void invalidNewFilters_are400_withEveryProblemListed() throws Exception {
        byHardware("""
                {"ports": ["usb-c", "firewire"], "minWifi": "Wi-Fi 8", "minBatteryWh": -5,
                 "storageTypes": ["floppy"], "minBluetooth": 0.5}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("ports[1]")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("minWifi")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("minBatteryWh")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("storageTypes[0]")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("minBluetooth")));
    }

    @Test
    void screenRangeTheWrongWayRound_is400() throws Exception {
        byHardware("{\"minDisplayIn\": 16, \"maxDisplayIn\": 13}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("minDisplayIn must not be more than maxDisplayIn"));
    }

    @Test
    void oneComputer_withFullSpecs() throws Exception {
        mvc.perform(get("/api/computers/C042"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brand").value("Apple"))
                .andExpect(jsonPath("$.storageType").value("NVMe SSD"))
                .andExpect(jsonPath("$.features.displayIn").value(14.2))
                .andExpect(jsonPath("$.features.batteryWh").value(72.4))
                .andExpect(jsonPath("$.features.ports.thunderbolt").value(3))
                .andExpect(jsonPath("$.features.ports.sdCard").value(1))
                .andExpect(jsonPath("$.features.bluetooth").value(5.3))
                .andExpect(jsonPath("$.features.confidence").value("high"));
        mvc.perform(get("/api/computers/C063"))
                .andExpect(jsonPath("$.features.displayIn").doesNotExist())
                .andExpect(jsonPath("$.features.wifi").doesNotExist());
        mvc.perform(get("/api/computers/C999"))
                .andExpect(status().isNotFound());
    }
}
