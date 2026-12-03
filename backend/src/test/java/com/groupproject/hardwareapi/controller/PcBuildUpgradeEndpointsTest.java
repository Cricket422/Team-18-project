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
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POST /api/pc-builds/upgrades through the whole app, with the in-memory sample parts. Public: no login or CSRF.
 * Parts are listed by part, in the order cpu, gpu, ram, storage ($.parts[0] is always the CPU).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("in-memory")
@IntegrationTest
class PcBuildUpgradeEndpointsTest {

    static final String CPU = "4dcfffec-423b-4052-8aca-db6c0f84bb43";          // AMD Ryzen 7 7800X3D
    static final String BOARD = "578fa78a-0ece-4592-ac81-d9bfbf4ace8e";        // ASRock B650 Pro RS (DDR5)
    static final String RAM_32 = "ef29d4c6-3a70-42cc-9952-34d38eeed6ad";       // 2 x 16 GB DDR5
    static final String RAM_16_DDR4 = "00224914-6d49-493d-8fda-5d0bfd2b087a";  // 1 x 16 GB DDR4
    static final String GPU = "f9166535-11dd-4b3b-91ad-7eff4e4ad5e0";          // RTX 4070
    static final String PSU = "14850433-fda4-4b97-9f26-5565dc606b19";          // 850 W
    static final String PSU_600_ONE_PLUG = "01951351-5d71-4947-b353-23856d9a6f70";
    static final String CASE = "af6bc043-68a5-4e6f-a632-65fc79050cea";
    static final String COOLER = "0b849da6-5d34-4623-b50d-8565cbbfdefe";
    static final String HDD = "6dd0af31-deb3-4af5-9f94-a234c4426f95";
    static final String I5_8400 = "04ee90ac-3af8-453e-afcb-1e0172871e42";
    static final String Z270 = "f0098a76-8239-48b3-acc2-6b57825d5dc4";
    static final String RAM_32_DDR4 = "0058e77c-1417-4afd-b864-54fd0f90cdab";
    static final String FLIGHT_SIM = "Microsoft Flight Simulator 2024";

    @Autowired
    private MockMvc mvc;

    private ResultActions upgrades(String json) throws Exception {
        return mvc.perform(post("/api/pc-builds/upgrades").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String build(String cpu, String board, String ram, String gpu, String psu, String extra) {
        return """
                {"cpu": "%s", "motherboard": "%s", %s %s "psu": "%s", "case": "%s", "cooler": "%s",
                 "storage": ["%s"] %s}
                """.formatted(cpu, board, ram == null ? "" : "\"ram\": [\"" + ram + "\"],",
                gpu == null ? "" : "\"gpu\": \"" + gpu + "\",", psu, CASE, COOLER, HDD, extra);
    }

    @Test
    void aBuildThatsEnough_needsNothing() throws Exception {
        upgrades(build(CPU, BOARD, RAM_32, GPU, PSU,
                        ", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appName").value(FLIGHT_SIM))
                .andExpect(jsonPath("$.verdictNow").value("Meets recommended"))
                .andExpect(jsonPath("$.parts[*].slot", contains("cpu", "gpu", "ram", "storage")))
                .andExpect(jsonPath("$.parts[*].upgradeNeeded", everyItem(is(false))))
                .andExpect(jsonPath("$.message", containsString("no upgrade needed")));
    }

    // Bug fixed: the same graphics chip was suggested several times (one per card maker).
    @RegressionTest
    @Test
    void noCard_suggestsTheLeastPowerfulCardsThatAreEnough_oneOfEachModel() throws Exception {
        upgrades(build(CPU, BOARD, RAM_32, null, PSU, ", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdictNow").value("Below minimum"))
                .andExpect(jsonPath("$.parts[1].slot").value("gpu"))
                .andExpect(jsonPath("$.parts[1].upgradeNeeded").value(true))
                .andExpect(jsonPath("$.parts[1].needs").value("G3D Mark 16026+, 8 GB+ of video memory"))
                .andExpect(jsonPath("$.parts[1].options", hasSize(3)))
                .andExpect(jsonPath("$.parts[1].options[*].action", everyItem(is("add"))))
                .andExpect(jsonPath("$.parts[1].options[0].part.name")
                        .value("Asus STRIX GAMING Advanced GeForce RTX 2070 8GB GDDR6 Black"))   // just enough
                .andExpect(jsonPath("$.parts[1].options[0].why", containsString("G3D Mark 16052 (needs 16026)")))
                .andExpect(jsonPath("$.parts[1].options[0].appVerdictAfter").value("Meets recommended"))
                .andExpect(jsonPath("$.parts[0].upgradeNeeded").value(false))
                .andExpect(jsonPath("$.message", containsString("upgrade the graphics card")));
    }

    @Test
    void cardsThePowerSupplyCantRun_areLeftOut() throws Exception {
        // the 600 W supply has one 8-pin plug: not enough for the RTX 2070, so the next cards up are offered
        upgrades(build(CPU, BOARD, RAM_32, null, PSU_600_ONE_PLUG,
                        ", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[1].options[*].part.name",
                        not(org.hamcrest.Matchers.hasItem("Asus STRIX GAMING Advanced GeForce RTX 2070 8GB GDDR6 Black"))))
                .andExpect(jsonPath("$.parts[1].options", not(empty())));
    }

    // Bug fixed: "add another of your kit" was offered for DDR4 RAM in a DDR5 board.
    @RegressionTest
    @Test
    void ram_replaceWithTheBoardsType_andTheOtherPartsTooAtOnce() throws Exception {
        // DDR4 in a DDR5 board, too little for the recommended 32 GB: replacing it with DDR5 is offered; adding
        // another of the DDR4 kit isn't, as it still wouldn't suit the board
        upgrades(build(CPU, BOARD, RAM_16_DDR4, null, PSU, ", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[2].slot").value("ram"))
                .andExpect(jsonPath("$.parts[2].upgradeNeeded").value(true))
                .andExpect(jsonPath("$.parts[2].options[*].action", everyItem(is("replace"))))
                .andExpect(jsonPath("$.parts[2].options[*].part.ramType", everyItem(is("DDR5"))))
                .andExpect(jsonPath("$.parts[2].options[0].part.capacityGb").value(32))
                .andExpect(jsonPath("$.message", containsString("graphics card and RAM")));
    }

    @Test
    void ram_addingAnotherOfYourKit_comesFirst() throws Exception {
        String kit16 = "007f6ea0-d1db-4c2d-824f-a44c766f8bfe";                  // 2 x 8 GB DDR4
        upgrades(build(I5_8400, Z270, kit16, GPU, PSU, ", \"app\": \"Blender\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[2].options[0].action").value("add"))
                .andExpect(jsonPath("$.parts[2].options[0].part.partId").value(kit16))
                .andExpect(jsonPath("$.parts[2].options[0].why", containsString("32 GB in all")));
    }

    // Bug fixed: a build with only a CPU crashed with a 500 error.
    @RegressionTest
    @Test
    void justACpu_stillAnswers_andRamWaitsForTheBoard() throws Exception {
        // no board, RAM, card, power supply, case or drive yet
        upgrades("{\"cpu\": \"" + CPU + "\", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"recommended\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[*].slot", contains("cpu", "gpu", "ram", "storage")))
                .andExpect(jsonPath("$.parts[1].options", not(empty())))
                .andExpect(jsonPath("$.parts[1].options[*].action", everyItem(is("add"))))
                .andExpect(jsonPath("$.parts[2].upgradeNeeded").value(true))
                .andExpect(jsonPath("$.parts[2].options", empty()))
                .andExpect(jsonPath("$.parts[2].note").value("Choose a motherboard first: which RAM fits depends on it."))
                .andExpect(jsonPath("$.parts[3].options", not(empty())));
    }

    @Test
    void cpu_mustFitTheBoard_orItSaysWhy() throws Exception {
        // an 8th-gen Intel CPU on a Z270 board: nothing fast enough in the sample fits that board
        upgrades(build(I5_8400, Z270, RAM_32_DDR4, GPU, PSU, ", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[0].upgradeNeeded").value(true))
                .andExpect(jsonPath("$.parts[0].options", empty()))
                .andExpect(jsonPath("$.parts[0].note", containsString("clashes with the rest of the build")))
                .andExpect(jsonPath("$.parts[0].note", containsString("LGA 1151")));
    }

    @Test
    void notOnThisOs_noUpgradeHelps() throws Exception {
        upgrades(build(CPU, BOARD, RAM_32, GPU, PSU, ", \"app\": \"" + FLIGHT_SIM + "\", \"os\": \"Linux\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdictNow").value("Not available on this OS"))
                .andExpect(jsonPath("$.parts", empty()))
                .andExpect(jsonPath("$.message", containsString("isn't available on Linux")));
    }

    @Test
    void badInput_is400() throws Exception {
        upgrades("{\"gpu\": \"" + GPU + "\", \"app\": \"Blender\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("cpu"));
        upgrades("{\"cpu\": \"" + CPU + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("app"));
        upgrades("{\"cpu\": \"" + CPU + "\", \"app\": \"Nope\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.unknownApps", contains("Nope")));
        upgrades("{\"cpu\": \"" + CPU + "\", \"app\": \"Blender\", \"target\": \"best\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("target"));
        upgrades("{\"cpu\": \"" + CPU + "\", \"app\": \"Blender\", \"limit\": 11}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("limit"));
    }

    @Test
    void aBrowserApp_needsNoUpgrade() throws Exception {
        upgrades("{\"cpu\": \"" + CPU + "\", \"app\": \"Microsoft Word\", \"os\": \"Linux\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdictNow").value("Runs in browser"))
                .andExpect(jsonPath("$.parts", empty()))
                .andExpect(jsonPath("$.message").value("Microsoft Word runs in a web browser on Linux, so it doesn't need any upgrade."));
    }

    // Bug fixed: for an app with no recommended figure for a part, the build was said to "already meet the
    // recommended spec", while the software check rated that part (and the build) "Meets minimum".
    @RegressionTest
    @Test
    void noRecommendedFigure_saysSoInsteadOfClaimingTheRecommendedSpec() throws Exception {
        upgrades(build(CPU, BOARD, RAM_32, GPU, PSU, ", \"app\": \"Microsoft Word\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdictNow").value("Meets minimum"))
                .andExpect(jsonPath("$.parts[*].upgradeNeeded", everyItem(is(false))))
                .andExpect(jsonPath("$.message", containsString("Microsoft Word recommends. It doesn't list a recommended")))
                .andExpect(jsonPath("$.message", containsString("RAM")))
                .andExpect(jsonPath("$.message", containsString("no upgrade needed")))
                .andExpect(jsonPath("$.message", not(containsString("already meets"))));
    }

    @Test
    void theMinimumTarget_isNamedInTheMessage() throws Exception {
        upgrades(build(CPU, BOARD, RAM_32, GPU, PSU, ", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"minimum\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verdictNow").value("Meets recommended"))
                .andExpect(jsonPath("$.message", containsString("minimum spec: no upgrade needed")));
    }

    @Test
    void cardOptions_sayTheyFitTheCaseAndPowerSupply() throws Exception {
        upgrades(build(CPU, BOARD, RAM_32, null, PSU, ", \"app\": \"" + FLIGHT_SIM + "\", \"target\": \"recommended\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[1].options[0].why", containsString("fits your case and power supply")));
    }
}
