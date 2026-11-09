package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.testing.IntegrationTest;
import com.groupproject.hardwareapi.testing.RegressionTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The PC builder endpoints through the whole app, with the in-memory sample parts (sample-pc-parts.json: 69 parts,
 * including every part in pc-builder/known_builds.json). No login or CSRF token is used anywhere: they're public.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class PcBuilderEndpointsTest {

    // the "good" build in known_builds.json
    static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";      // AMD Ryzen 7 7800X3D (AM5)
    static final String BOARD = "578fa78a-0ece-4592-ac81-d9bfbf4ace8e";    // ASRock B650 Pro RS WiFi DDR5 ATX
    static final String RAM = "ef29d4c6-3a70-42cc-9952-34d38eeed6ad";
    static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";      // RTX 4070
    static final String PSU = "14850433-fda4-4b97-9f26-5565dc606b19";
    static final String CASE = "af6bc043-68a5-4e6f-a632-65fc79050cea";
    static final String COOLER = "0b849da6-5d34-4623-b50d-8565cbbfdefe";
    static final String HDD = "6dd0af31-deb3-4af5-9f94-a234c4426f95";
    static final String INTEL_BOARD = "000deb7d-a2c6-4134-9d33-ffc0508cb277"; // ASUS B760M-AYW WIFI D4 (LGA 1700)

    static final String GOOD_BUILD = """
            {"cpu": "%s", "motherboard": "%s", "ram": ["%s"], "gpu": "%s", "psu": "%s", "case": "%s",
             "cooler": "%s", "storage": ["%s"]}
            """.formatted(CPU, BOARD, RAM, GPU, PSU, CASE, COOLER, HDD);

    @Autowired
    private MockMvc mvc;

    // ------------------------------------------------------------ GET /api/pc-parts

    @Test
    void search_withNothingChosen_listsTheType_unchecked() throws Exception {
        mvc.perform(get("/api/pc-parts").param("type", "motherboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(11))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.offset").value(0))
                .andExpect(jsonPath("$.items", hasSize(11)))
                .andExpect(jsonPath("$.items[0].part.name")
                        .value("ASROCK PHANTOM GAMING B760I LIGHTNING WIFI LGA1700 DDR5 MINI-ITX"))
                .andExpect(jsonPath("$.items[0].part.partType").value("motherboard"))
                .andExpect(jsonPath("$.items[*].verdict", everyItem(nullValue())))
                .andExpect(jsonPath("$.items[0].checks", empty()));
    }

    @Test
    void search_byName_andTypeInAnyCase() throws Exception {
        mvc.perform(get("/api/pc-parts").param("type", "Motherboard").param("q", "  B650  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[*].part.name",
                        contains("ASRock B650 Pro RS WiFi DDR5 ATX", "MSI PRO B650M-P")));
    }

    @Test
    void search_pages() throws Exception {
        mvc.perform(get("/api/pc-parts").param("type", "motherboard").param("limit", "4").param("offset", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(11))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[2].part.name").value("MSI PRO B650M-P"));
        mvc.perform(get("/api/pc-parts").param("type", "motherboard").param("offset", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(11))
                .andExpect(jsonPath("$.items", empty()));
    }

    @Test
    void search_motherboardsForAChosenCpu_leavesOutOnesThatWontWork() throws Exception {
        mvc.perform(get("/api/pc-parts").param("type", "motherboard").param("cpu", CPU))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))                 // the five AM5 boards
                .andExpect(jsonPath("$.items[*].verdict", everyItem(is("works"))))
                .andExpect(jsonPath("$.items[0].checks[0].check").value("cpu_socket"))
                .andExpect(jsonPath("$.items[0].checks[0].status").value("ok"));
    }

    @Test
    void search_showAll_putsTheOnesThatWontWorkLast() throws Exception {
        mvc.perform(get("/api/pc-parts").param("type", "motherboard").param("cpu", CPU).param("showAll", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(11))
                .andExpect(jsonPath("$.items[4].verdict").value("works"))
                .andExpect(jsonPath("$.items[5].verdict").value("won't work"))
                .andExpect(jsonPath("$.items[10].verdict").value("won't work"))
                .andExpect(jsonPath("$.items[10].checks[0].status").value("problem"));
    }

    @Test
    void search_ramForAChosenBoard_onlyTheRightType() throws Exception {
        mvc.perform(get("/api/pc-parts").param("type", "ram").param("motherboard", BOARD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))                 // the DDR5 kits
                .andExpect(jsonPath("$.items[*].part.ramType", everyItem(is("DDR5"))));
    }

    @Test
    void search_resultReplacesTheChosenPartOfItsType() throws Exception {
        // with a whole build chosen, each case is checked in place of the chosen one, not as a second case
        mvc.perform(get("/api/pc-parts").param("type", "case").param("q", "apnx v1")
                        .param("cpu", CPU).param("motherboard", BOARD).param("gpu", GPU).param("psu", PSU)
                        .param("case", CASE).param("cooler", COOLER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].part.partId").value(CASE))
                .andExpect(jsonPath("$.items[0].verdict").value("works"))
                .andExpect(jsonPath("$.items[0].checks[*].check",
                        contains("board_case", "gpu_length", "cooler_case", "psu_case")));
    }

    @Test
    void search_leavesOutChecksBetweenTheChosenParts() throws Exception {
        // the CPU and board are chosen; a graphics card result only shows checks that involve the card
        mvc.perform(get("/api/pc-parts").param("type", "gpu").param("q", "rtx 4070")
                        .param("cpu", CPU).param("motherboard", BOARD).param("psu", PSU))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].checks[*].check", contains("psu_wattage", "psu_connectors")));
    }

    @Test
    void search_badInput_is400() throws Exception {
        mvc.perform(get("/api/pc-parts"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/pc-parts").param("type", "tpu"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors",
                        hasItem("type must be cpu, motherboard, ram, gpu, psu, case, cooler or storage")));
        mvc.perform(get("/api/pc-parts").param("type", "cpu").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem("limit must be at least 1")));
        mvc.perform(get("/api/pc-parts").param("type", "cpu").param("q", "x".repeat(61)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem("q must be at most 60 characters")));
        mvc.perform(get("/api/pc-parts").param("type", "cpu").param("showAll", "maybe"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void search_chosenPartsMustExistAndBeTheRightType() throws Exception {
        mvc.perform(get("/api/pc-parts").param("type", "motherboard").param("cpu", "not-an-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("cpu"))
                .andExpect(jsonPath("$.errors[0].message").value("no PC part with ID not-an-id"));
        mvc.perform(get("/api/pc-parts").param("type", "motherboard").param("cpu", GPU))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("ASUS Dual GeForce RTX 4070 12GB GDDR6X is a gpu, not a cpu"));
        mvc.perform(get("/api/pc-parts").param("type", "cooler").param("ram", RAM).param("ram", CPU))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("ram[1]"));
    }

    // ------------------------------------------------------------ GET /api/pc-parts/{id}

    @Test
    void getOne_hasEveryFieldOfItsType() throws Exception {
        mvc.perform(get("/api/pc-parts/" + CPU.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partId").value(CPU))
                .andExpect(jsonPath("$.partType").value("cpu"))
                .andExpect(jsonPath("$.name").value("AMD Ryzen 7 7800X3D"))
                .andExpect(jsonPath("$.socket").value("AM5"))
                .andExpect(jsonPath("$.tdpW").value(120))
                .andExpect(jsonPath("$.active").value(true));
        mvc.perform(get("/api/pc-parts/" + CASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partType").value("case"))
                .andExpect(jsonPath("$.boardSizes", hasItem("ATX")));
    }

    @Test
    void getOne_unknown_is404() throws Exception {
        mvc.perform(get("/api/pc-parts/00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No PC part with ID 00000000-0000-0000-0000-000000000000"));
        mvc.perform(get("/api/pc-parts/19fbd8f2"))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------ POST /api/pc-builds/check

    @Test
    void check_aGoodBuildWorks_withNoLoginOrCsrfToken() throws Exception {
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON).content(GOOD_BUILD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("works"))
                .andExpect(jsonPath("$.checks", hasSize(12)))
                .andExpect(jsonPath("$.checks[*].status", everyItem(is("ok"))))
                .andExpect(jsonPath("$.missing", empty()))
                .andExpect(jsonPath("$.parts.cpu[0].name").value("AMD Ryzen 7 7800X3D"))
                .andExpect(jsonPath("$.parts.case[0].partType").value("case"))
                .andExpect(jsonPath("$.parts.storage", hasSize(1)));
    }

    @Test
    void check_aPartialBuild_saysWhatsMissing() throws Exception {
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpu\": \"%s\", \"motherboard\": \"%s\"}".formatted(CPU, BOARD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("works"))
                .andExpect(jsonPath("$.checks[*].check", contains("cpu_socket")))
                .andExpect(jsonPath("$.missing", hasItem("psu")));
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks", empty()))
                .andExpect(jsonPath("$.missing", hasItem("cpu")));
    }

    @Test
    void check_aBadBuild_wontWork() throws Exception {
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON)
                        .content(GOOD_BUILD.replace(BOARD, INTEL_BOARD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("won't work"))
                .andExpect(jsonPath("$.checks[0].check").value("cpu_socket"))
                .andExpect(jsonPath("$.checks[0].status").value("problem"));
    }

    @Test
    void check_badInput_is400() throws Exception {
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"psu\": \"" + CPU + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("psu"));
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ram\": [\"%s\", \"%s\", \"%s\", \"%s\", \"%s\"]}".formatted(RAM, RAM, RAM, RAM, RAM)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("ram"))
                .andExpect(jsonPath("$.errors[0].message").value("at most 4 RAM kits"));
        mvc.perform(post("/api/pc-builds/check").contentType(MediaType.APPLICATION_JSON).content("{\"cpu\": "))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/pc-builds/check"))
                .andExpect(status().isMethodNotAllowed());
    }

    // ------------------------------------------------------------ POST /api/pc-builds/software

    static final String I7_8700 = "31fc5960-2957-41b4-b592-3565bc9b5aea";   // built-in Intel UHD Graphics 630
    static final String I5_12400F = "19fbd8f2-a226-4b83-9e5d-683db638d337"; // no built-in graphics
    static final String RAM_16GB = "007f6ea0-d1db-4c2d-824f-a44c766f8bfe";
    static final String SSD_1TB = "003af514-dcb8-4480-982f-32066af96ef6";
    static final String FLIGHT_SIM = "Microsoft Flight Simulator 2024";

    @Test
    void software_aGoodBuild_withNoLoginOrCsrfToken() throws Exception {
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON).content(GOOD_BUILD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.os").value("Windows"))
                .andExpect(jsonPath("$.buildVerdict").value("works"))
                .andExpect(jsonPath("$.graphics").value("ASUS Dual GeForce RTX 4070 12GB GDDR6X"))
                .andExpect(jsonPath("$.apps", hasSize(8)))
                .andExpect(jsonPath("$.summary['Meets recommended']").value(3))
                .andExpect(jsonPath("$.summary['Meets minimum']").value(4))
                .andExpect(jsonPath("$.notes[0]").value(org.hamcrest.Matchers.startsWith("Storage is checked one app at a time")));
    }

    @Test
    void software_eachAppShowsEveryPart() throws Exception {
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON)
                        .content(GOOD_BUILD.replace("}", ", \"apps\": [\"" + FLIGHT_SIM + "\"]}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apps", hasSize(1)))
                .andExpect(jsonPath("$.apps[0].appName").value(FLIGHT_SIM))
                .andExpect(jsonPath("$.apps[0].verdict").value("Meets recommended"))
                .andExpect(jsonPath("$.apps[0].cpu.verdict").value("Meets recommended"))
                .andExpect(jsonPath("$.apps[0].gpu.verdict").value("Meets recommended"))
                .andExpect(jsonPath("$.apps[0].ram.haveGb").value(32))
                .andExpect(jsonPath("$.apps[0].ram.minGb").value(16))
                .andExpect(jsonPath("$.apps[0].storage.haveGb").value(4000))
                .andExpect(jsonPath("$.notes", empty()));
    }

    @Test
    void software_withoutACard_usesBenchmarkedBuiltInGraphics() throws Exception {
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON).content("""
                        {"cpu": "%s", "ram": ["%s"], "storage": ["%s"], "apps": ["%s", "Microsoft Word"]}
                        """.formatted(I7_8700, RAM_16GB, SSD_1TB, FLIGHT_SIM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.graphics").value("Intel UHD Graphics 630 (built into the CPU)"))
                .andExpect(jsonPath("$.apps[0].appName").value(FLIGHT_SIM))
                .andExpect(jsonPath("$.apps[0].verdict").value("Below minimum"))
                .andExpect(jsonPath("$.apps[0].reasons", hasItem(org.hamcrest.Matchers.startsWith("Graphics: G3D Mark 1224"))))
                .andExpect(jsonPath("$.apps[1].verdict").value("Meets minimum"));
    }

    @Test
    void software_noGraphicsAtAll_andLinux() throws Exception {
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON).content("""
                        {"cpu": "%s", "os": "Linux", "apps": ["%s", "Steam"]}
                        """.formatted(I5_12400F, FLIGHT_SIM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.os").value("Linux"))
                .andExpect(jsonPath("$.graphics").value(nullValue()))
                .andExpect(jsonPath("$.notes[0]").value(org.hamcrest.Matchers.containsString("can't show a picture")))
                .andExpect(jsonPath("$.apps[0].verdict").value("Not available on this OS"))
                .andExpect(jsonPath("$.apps[1].verdict").value("Below minimum"));
    }

    @Test
    void software_unscoredBuiltInGraphics_cantTell() throws Exception {
        // the Core Ultra 5 245K's built-in graphics have no PassMark score
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON).content("""
                        {"cpu": "7cbf59b4-fe0b-4941-8d69-51bb87d8fe51", "ram": ["%s"], "storage": ["%s"], "apps": ["%s"]}
                        """.formatted(RAM, HDD, FLIGHT_SIM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.graphics").value("Intel Xe-LPG Graphics"))
                .andExpect(jsonPath("$.apps[0].verdict").value("Can't tell"));
    }

    // Data fix: Ryzen 7000/9000 built-in graphics had no benchmark, so apps were "Can't tell".
    @RegressionTest
    @Test
    void software_ryzen7000BuiltInGraphics_areScored() throws Exception {
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON).content("""
                        {"cpu": "%s", "ram": ["%s"], "storage": ["%s"], "apps": ["%s"]}
                        """.formatted(CPU, RAM, HDD, FLIGHT_SIM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.graphics").value("Radeon Graphics (Ryzen 7000/9000 desktop) (built into the CPU)"))
                .andExpect(jsonPath("$.apps[0].verdict").value("Below minimum"))
                .andExpect(jsonPath("$.apps[0].reasons", hasItem(org.hamcrest.Matchers.startsWith("Graphics: G3D Mark 1586"))));
    }

    @Test
    void software_badInput_is400() throws Exception {
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gpu\": \"" + GPU + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("cpu"));
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpu\": \"" + CPU + "\", \"os\": \"macOS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("os"));
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpu\": \"" + CPU + "\", \"apps\": [\"Nope\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.unknownApps", contains("Nope")));
        mvc.perform(post("/api/pc-builds/software").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpu\": \"" + GPU + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.endsWith("is a gpu, not a cpu")));
    }
}
