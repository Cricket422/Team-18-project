package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import com.groupproject.hardwareapi.model.CatalogueApp;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Read-only access to the hardware catalogue (the {@code catalogue} schema).
 *
 * <p>Two implementations: {@link SqlCatalogueDao} (PostgreSQL, the default) and
 * {@link InMemoryCatalogueDao} (the bundled sample data, active with the "in-memory" profile).
 * The services only ever see this interface, so they don't know or care which one they got.
 *
 * <p>Each query's result already has exactly the shape the API returns, so the DAO maps rows
 * straight into the response DTOs; there's no separate entity class to copy through.
 */
public interface CatalogueDao {

    /**
     * Q1: active computers that run every one of {@code appNames} on their own OS.
     * Best first: most apps at the recommended spec, then newest.
     *
     * @param appNames distinct, existing app names (the service checks this first)
     */
    List<ComputerRecommendation> findComputersRunningAll(List<String> appNames, int limit);

    /**
     * Q4: active computers matching every filter that is set, with their storage and features. Newest first.
     * Screen, battery, port, Wi-Fi and Bluetooth filters only match computers that have that feature recorded.
     */
    List<ComputerSummary> searchComputers(HardwareSearchRequest criteria, int limit);

    /** Q2: apps that run on a computer, best verdicts first. Linux verdicts only when {@code includeLinux}. */
    List<AppOnComputer> findAppsRunningOn(String computerId, boolean includeLinux, int limit);

    /** Q3: the verdict for one app on one computer's own OS, with failing components. Empty if either doesn't exist. */
    Optional<CompatibilityResult> findCompatibility(String computerId, String appName);

    /** Active apps for the website's picker, sorted by category then name. {@code category} null = all. */
    List<ApplicationSummary> findActiveApplications(String category);

    /** Which of {@code appNames} are real, active apps. Used to reject unknown names with a helpful error. */
    Set<String> findActiveAppNames(Collection<String> appNames);

    /** True if the computer exists, including retired ones (users may have saved them). */
    boolean computerExists(String computerId);

    /** The ID of the catalogue computer with this model name (ignoring case), including retired ones. */
    Optional<String> findComputerIdByModel(String model);

    /**
     * One computer with its storage and features (screen, battery, ports, wireless), including retired ones
     * (users may have saved them). Empty if it doesn't exist.
     */
    Optional<ComputerSummary> findComputer(String computerId);

    /** The ID of the app with this name (ignoring case), including retired ones. */
    Optional<Integer> findAppIdByName(String appName);

    /**
     * One app with its requirement rows (sorted by OS name), including retired apps. Empty if it doesn't exist.
     */
    Optional<CatalogueApp> findApp(int appId);
}
