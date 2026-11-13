package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import com.groupproject.hardwareapi.model.AppRequirementRow;
import com.groupproject.hardwareapi.model.CatalogueApp;
import com.groupproject.hardwareapi.testing.RegressionTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks every {@link CatalogueDao} method against sample-catalogue.json. Subclasses supply the DAO,
 * so the in-memory and SQL versions must give identical answers. The expected values were produced by
 * running the group's SQL queries on that same sample data in PostgreSQL.
 *
 * Sample: 8 apps; computers C007, C022, C042, C046, C048, C061, C063, and C065 (retired, is_active = false).
 */
@RegressionTest
abstract class CatalogueDaoContractTest {

    protected abstract CatalogueDao dao();

    private static List<String> ids(List<?> rows) {
        return rows.stream().map(r -> r instanceof ComputerRecommendation c ? c.computerId()
                : ((ComputerSummary) r).computerId()).toList();
    }

    // ------------------------------------------------------------------ Q1

    @Test
    void q1_returnsComputersRunningEveryApp_bestFirst() {
        List<ComputerRecommendation> result = dao().findComputersRunningAll(
                List.of("Microsoft Flight Simulator 2024", "DaVinci Resolve"), 10);

        assertThat(ids(result)).containsExactly("C022", "C007");
        assertThat(result.get(0).appsAtRecommended()).isEqualTo(1);
        assertThat(result.get(0).brand()).isEqualTo("Alienware");
        assertThat(result.get(0).formFactor()).isEqualTo("laptop");
        assertThat(result.get(1).appsAtRecommended()).isZero();
    }

    @Test
    void q1_tiesAreNewestFirst_andRetiredComputersAreHidden() {
        List<ComputerRecommendation> result = dao().findComputersRunningAll(List.of("Microsoft Word", "Steam"), 10);

        assertThat(ids(result)).containsExactly("C046", "C007", "C022", "C042", "C061", "C048", "C063");
        assertThat(ids(result)).doesNotContain("C065");
    }

    @Test
    void q1_respectsLimit() {
        assertThat(ids(dao().findComputersRunningAll(List.of("Microsoft Word"), 2))).containsExactly("C046", "C007");
    }

    // ------------------------------------------------------------------ Q4

    @Test
    void q4_noFilters_returnsAllActiveComputers_newestFirst() {
        List<ComputerSummary> result = dao().searchComputers(new HardwareSearchRequest(null, null, null, null, null), 10);

        assertThat(ids(result)).containsExactly("C046", "C007", "C022", "C042", "C061", "C048", "C063");
    }

    @Test
    void q4_combinesFilters() {
        var criteria = new HardwareSearchRequest(null, List.of("Windows"), List.of("laptop"), new BigDecimal("16"), null);

        List<ComputerSummary> result = dao().searchComputers(criteria, 10);

        assertThat(ids(result)).containsExactly("C007", "C022", "C061");
        assertThat(result.get(1).ramGb()).isEqualByComparingTo("32");
        assertThat(result.get(2).ramUpgrade()).isEqualTo("Soldered (not upgradeable)");
    }

    @Test
    void q4_brandListMatchesAnyOfThem() {
        var criteria = new HardwareSearchRequest(List.of("Apple", "Dell"), null, null, null, null);

        assertThat(ids(dao().searchComputers(criteria, 10))).containsExactly("C046", "C042", "C061", "C048");
    }

    @Test
    void q4_respectsLimit() {
        assertThat(dao().searchComputers(new HardwareSearchRequest(null, null, null, null, null), 3)).hasSize(3);
    }

    // ------------------------------------------------------------------ Q2

    @Test
    void q2_nativeOsOnly_bestVerdictsFirst() {
        List<AppOnComputer> result = dao().findAppsRunningOn("C063", false, 50);

        assertThat(result).extracting(AppOnComputer::appName).containsExactly(
                "Docker Desktop", "Visual Studio Code", "Adobe Photoshop", "Blender", "Steam", "Microsoft Word");
        assertThat(result).allSatisfy(a -> assertThat(a.os()).isEqualTo("Windows"));
        assertThat(result.get(0).verdict()).isEqualTo("Meets recommended");
    }

    @Test
    void q2_withLinux_addsLinuxVerdictsAfterNativeOnes() {
        List<AppOnComputer> result = dao().findAppsRunningOn("C063", true, 50);

        assertThat(result).hasSize(11);
        assertThat(result.get(6)).isEqualTo(new AppOnComputer(
                "Visual Studio Code", "Development", "Linux", "Meets recommended", "if Linux is installed"));
        assertThat(result.get(10)).isEqualTo(new AppOnComputer(
                "Microsoft Word", "Office", "Linux", "Runs in browser", null));
    }

    @Test
    void q2_respectsLimit() {
        assertThat(dao().findAppsRunningOn("C063", true, 4)).hasSize(4);
    }

    // ------------------------------------------------------------------ Q3

    @Test
    void q3_failingApp_listsComponentsInOrder() {
        CompatibilityResult result = dao().findCompatibility("C063", "Microsoft Flight Simulator 2024").orElseThrow();

        assertThat(result.verdict()).isEqualTo("Fails minimum");
        assertThat(result.upgradePath()).isEqualTo("Possibly");
        assertThat(result.issues()).extracting(CompatibilityIssue::component).containsExactly("ram", "cpu", "gpu");
        assertThat(result.issues().get(0).required()).isEqualTo("16 GB");
        assertThat(result.issues().get(0).computerHas()).isEqualTo("8 GB");
    }

    @Test
    void q3_runningApp_hasNoIssues() {
        CompatibilityResult result = dao().findCompatibility("C042", "Microsoft Word").orElseThrow();

        assertThat(result.verdict()).isEqualTo("Meets minimum");
        assertThat(result.upgradePath()).isNull();
        assertThat(result.issues()).isEmpty();
    }

    @Test
    void q3_unknownAppOrComputer_isEmpty() {
        assertThat(dao().findCompatibility("C063", "Not A Real App")).isEmpty();
        assertThat(dao().findCompatibility("C999", "Blender")).isEmpty();
    }

    // ------------------------------------------------------------------ lookups

    @Test
    void applications_sortedByCategoryThenName() {
        assertThat(dao().findActiveApplications(null)).extracting(ApplicationSummary::appName).containsExactly(
                "Adobe Photoshop", "Blender", "DaVinci Resolve", "Docker Desktop", "Visual Studio Code",
                "Microsoft Flight Simulator 2024", "Steam", "Microsoft Word");
    }

    @Test
    void applications_filteredByCategory() {
        assertThat(dao().findActiveApplications("Gaming")).containsExactly(
                new ApplicationSummary(111, "Microsoft Flight Simulator 2024", "Gaming"),
                new ApplicationSummary(69, "Steam", "Gaming"));
    }

    @Test
    void activeAppNames_returnsOnlyRealOnes() {
        assertThat(dao().findActiveAppNames(List.of("Blender", "Not A Real App"))).isEqualTo(Set.of("Blender"));
    }

    @Test
    void computerExists_includesRetiredComputers() {
        assertThat(dao().computerExists("C065")).isTrue();
        assertThat(dao().computerExists("C999")).isFalse();
    }

    @Test
    void findComputer_includesRetiredComputers() {
        ComputerSummary pc = dao().findComputer("C063").orElseThrow();
        assertThat(pc.brand()).isEqualTo("HP");
        assertThat(pc.model()).isEqualTo("EliteDesk 800 G4 SFF (i5-8500, 8 GB, 256 GB)");
        assertThat(pc.year()).isEqualTo(2018);
        assertThat(pc.formFactor()).isEqualTo("desktop");
        assertThat(pc.ramGb()).isEqualByComparingTo("8");
        assertThat(pc.ramUpgrade()).isEqualTo("4 DIMM slots");
        assertThat(dao().findComputer("C065")).isPresent();
        assertThat(dao().findComputer("C999")).isEmpty();
    }

    @Test
    void findAppIdByName_ignoresCase() {
        assertThat(dao().findAppIdByName("Blender")).contains(53);
        assertThat(dao().findAppIdByName("visual studio code")).contains(58);
        assertThat(dao().findAppIdByName("Not A Real App")).isEmpty();
    }

    @Test
    void findApp_withItsRequirements_sortedByOs() {
        CatalogueApp blender = dao().findApp(53).orElseThrow();
        assertThat(blender.appName()).isEqualTo("Blender");
        assertThat(blender.category()).isEqualTo("Creative");
        assertThat(blender.active()).isTrue();
        assertThat(blender.requirements()).extracting(AppRequirementRow::os).containsExactly("Linux", "Windows", "macOS");
        AppRequirementRow mac = blender.requirements().get(2);
        assertThat(mac.availability()).isEqualTo("Native");
        assertThat(mac.osVersions()).isEqualTo("macOS 13+ (Apple silicon only)");
        assertThat(mac.minCpu()).isEqualTo("Apple silicon");
        assertThat(mac.minRamGb()).isEqualByComparingTo("8");
        assertThat(mac.recRamGb()).isEqualByComparingTo("32");
        assertThat(mac.minVramGb()).isNull();
        assertThat(mac.sourceUrl()).isEqualTo("https://www.blender.org/download/requirements/");
        assertThat(dao().findApp(99_999)).isEmpty();
    }
}
