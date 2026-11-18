package com.groupproject.hardwareapi.dao;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerFeatures;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import com.groupproject.hardwareapi.model.AppRequirementRow;
import com.groupproject.hardwareapi.model.CatalogueApp;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Serves the small sample catalogue in {@code sample-catalogue.json} (real rows taken from hardware.db)
 * with plain Java instead of SQL. Active with the "in-memory" profile, so the API can run with no database,
 * and used by the tests. Each method mirrors the matching query in {@link SqlCatalogueDao};
 * {@code CatalogueDaoContractTest} checks that both give the same answers.
 */
@Repository
@Profile("in-memory")
public class InMemoryCatalogueDao implements CatalogueDao {

    private static final String MEETS_RECOMMENDED = "Meets recommended";

    // One record per table row; field names match the JSON (snake_case) via the ObjectMapper below.
    record VerdictRow(String verdict, int sortRank, boolean runs) { }

    record AppRow(int appId, String appName, String category, @JsonProperty("is_active") boolean active) { }

    record ComputerRow(String computerId, String brand, String model, int year, String formFactor, String os,
                       BigDecimal ramGb, String ramUpgrade, BigDecimal storageGb, String storageType,
                       @JsonProperty("is_active") boolean active) { }

    record FeatureRow(String computerId, BigDecimal displayIn, BigDecimal batteryWh, BigDecimal batteryClaimedHours,
                      // explicit names: Jackson would read "usbCPorts" as "usb_cports"
                      @JsonProperty("usb_c_ports") int usbCPorts, int thunderboltPorts,
                      @JsonProperty("usb_a_ports") int usbAPorts, int hdmiPorts, int displayportPorts,
                      int ethernetPorts, int sdCardSlots, int headphoneJacks, String wifiStandard,
                      BigDecimal bluetoothVersion, String specConfidence) {

        ComputerFeatures toFeatures() {
            return new ComputerFeatures(displayIn, batteryWh, batteryClaimedHours,
                    new ComputerFeatures.Ports(usbCPorts, thunderboltPorts, usbAPorts, hdmiPorts, displayportPorts,
                            ethernetPorts, sdCardSlots, headphoneJacks),
                    wifiStandard, bluetoothVersion, specConfidence);
        }

        /** True if it has at least one of this port ("usb-c", "hdmi", ...). */
        boolean has(String port) {
            return switch (port) {
                case "usb-c" -> usbCPorts > 0;
                case "thunderbolt" -> thunderboltPorts > 0;
                case "usb-a" -> usbAPorts > 0;
                case "hdmi" -> hdmiPorts > 0;
                case "displayport" -> displayportPorts > 0;
                case "ethernet" -> ethernetPorts > 0;
                case "sd-card" -> sdCardSlots > 0;
                case "headphone" -> headphoneJacks > 0;
                default -> false;
            };
        }
    }

    record CompatRow(String computerId, int appId, String os, @JsonProperty("is_native_os") boolean nativeOs,
                     String verdict, String detail, String caveats, String upgradePath) { }

    record IssueRow(String computerId, int appId, String os, int issueNo, String issueType, String component,
                    String problem, String required, String computerHas, String upgradePossible, String upgradeNote) { }

    record AppReqRow(int appId, String os, String availability, String osVersions, String minCpu,
                     BigDecimal minRamGb, String minGpu, BigDecimal minVramGb, BigDecimal minStorageGb, String recCpu,
                     BigDecimal recRamGb, String recGpu, BigDecimal recVramGb, BigDecimal recStorageGb, String notes,
                     String sourceUrl) {

        AppRequirementRow toRow() {
            return new AppRequirementRow(os, availability, osVersions, minCpu, minRamGb, minGpu, minVramGb,
                    minStorageGb, recCpu, recRamGb, recGpu, recVramGb, recStorageGb, notes, sourceUrl);
        }
    }

    record SampleCatalogue(List<VerdictRow> verdictType, List<AppRow> application,
                           List<AppReqRow> appRequirement, List<ComputerRow> computer,
                           List<FeatureRow> computerFeature,
                           List<CompatRow> compatibility, List<IssueRow> compatibilityIssue) { }

    private final Map<String, VerdictRow> verdicts;
    private final Map<Integer, AppRow> appsById;
    private final List<AppRow> apps;
    private final List<AppReqRow> appRequirements;
    private final List<ComputerRow> computers;
    private final Map<String, FeatureRow> features;   // by computer_id
    private final List<CompatRow> compatibility;
    private final List<IssueRow> issues;

    public InMemoryCatalogueDao() {
        this("/sample-catalogue.json");
    }

    InMemoryCatalogueDao(String resource) {
        SampleCatalogue data = load(resource);
        verdicts = data.verdictType().stream().collect(Collectors.toMap(VerdictRow::verdict, Function.identity()));
        apps = data.application();
        appsById = apps.stream().collect(Collectors.toMap(AppRow::appId, Function.identity()));
        appRequirements = data.appRequirement() == null ? List.of() : data.appRequirement();
        computers = data.computer();
        features = (data.computerFeature() == null ? List.<FeatureRow>of() : data.computerFeature()).stream()
                .collect(Collectors.toMap(FeatureRow::computerId, Function.identity()));
        compatibility = data.compatibility();
        issues = data.compatibilityIssue();
    }

    private static SampleCatalogue load(String resource) {
        ObjectMapper mapper = new ObjectMapper()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = InMemoryCatalogueDao.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + resource);
            }
            return mapper.readValue(in, SampleCatalogue.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't read " + resource, e);
        }
    }

    @Override
    public List<ComputerRecommendation> findComputersRunningAll(List<String> appNames, int limit) {
        Set<Integer> wantedAppIds = apps.stream()
                .filter(a -> appNames.contains(a.appName()))
                .map(AppRow::appId)
                .collect(Collectors.toSet());

        return computers.stream()
                .filter(ComputerRow::active)
                .map(c -> {
                    List<CompatRow> rows = compatibility.stream()
                            .filter(x -> x.computerId().equals(c.computerId()) && x.nativeOs()
                                    && wantedAppIds.contains(x.appId()))
                            .toList();
                    boolean runsAll = rows.size() == appNames.size()
                            && rows.stream().allMatch(x -> verdicts.get(x.verdict()).runs());
                    if (!runsAll) {
                        return null;
                    }
                    int atRecommended = (int) rows.stream().filter(x -> MEETS_RECOMMENDED.equals(x.verdict())).count();
                    return new ComputerRecommendation(c.computerId(), c.brand(), c.model(), c.year(),
                            c.formFactor(), c.os(), atRecommended);
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(ComputerRecommendation::appsAtRecommended).reversed()
                        .thenComparing(Comparator.comparingInt(ComputerRecommendation::year).reversed())
                        .thenComparing(ComputerRecommendation::computerId))
                .limit(limit)
                .toList();
    }

    @Override
    public List<ComputerSummary> searchComputers(HardwareSearchRequest criteria, int limit) {
        return computers.stream()
                .filter(ComputerRow::active)
                .filter(c -> criteria.brands().isEmpty() || criteria.brands().contains(c.brand()))
                .filter(c -> criteria.oses().isEmpty() || criteria.oses().contains(c.os()))
                .filter(c -> criteria.formFactors().isEmpty() || criteria.formFactors().contains(c.formFactor()))
                .filter(c -> criteria.minRamGb() == null || c.ramGb().compareTo(criteria.minRamGb()) >= 0)
                .filter(c -> atLeast(c.storageGb(), criteria.minStorageGb()))
                .filter(c -> criteria.storageTypes().isEmpty() || criteria.storageTypes().contains(c.storageType()))
                .filter(c -> matchesFeatures(features.get(c.computerId()), criteria))
                .sorted(Comparator.comparingInt(ComputerRow::year).reversed()
                        .thenComparing(ComputerRow::brand)
                        .thenComparing(ComputerRow::computerId))
                .limit(limit)
                .map(this::summary)
                .toList();
    }

    /** Same rules as the SQL: a feature filter needs that feature recorded (null never matches). */
    private static boolean matchesFeatures(FeatureRow f, HardwareSearchRequest c) {
        boolean anyFeatureFilter = c.minDisplayIn() != null || c.maxDisplayIn() != null || c.minBatteryWh() != null
                || !c.ports().isEmpty() || c.minWifi() != null || c.minBluetooth() != null;
        if (f == null) {
            return !anyFeatureFilter;
        }
        Integer wifiRank = f.wifiStandard() == null ? null : HardwareSearchRequest.WIFI_ORDER.indexOf(f.wifiStandard()) + 1;
        Integer minWifiRank = c.minWifiRank();
        return atLeast(f.displayIn(), c.minDisplayIn())
                && atMost(f.displayIn(), c.maxDisplayIn())
                && atLeast(f.batteryWh(), c.minBatteryWh())
                && c.ports().stream().allMatch(f::has)
                && (minWifiRank == null || (wifiRank != null && wifiRank >= minWifiRank))
                && atLeast(f.bluetoothVersion(), c.minBluetooth());
    }

    /** True if there's no minimum, or the value is known and at least the minimum. */
    private static boolean atLeast(BigDecimal value, BigDecimal minimum) {
        return minimum == null || (value != null && value.compareTo(minimum) >= 0);
    }

    private static boolean atMost(BigDecimal value, BigDecimal maximum) {
        return maximum == null || (value != null && value.compareTo(maximum) <= 0);
    }

    private ComputerSummary summary(ComputerRow c) {
        FeatureRow f = features.get(c.computerId());
        return new ComputerSummary(c.computerId(), c.brand(), c.model(), c.year(), c.formFactor(), c.os(), c.ramGb(),
                c.ramUpgrade(), c.storageGb(), c.storageType(), f == null ? null : f.toFeatures());
    }

    @Override
    public List<AppOnComputer> findAppsRunningOn(String computerId, boolean includeLinux, int limit) {
        record Row(CompatRow x, AppRow app, VerdictRow verdict) { }
        return compatibility.stream()
                .filter(x -> x.computerId().equals(computerId) && (x.nativeOs() || includeLinux))
                .map(x -> new Row(x, appsById.get(x.appId()), verdicts.get(x.verdict())))
                .filter(r -> r.app().active() && r.verdict().runs())
                .sorted(Comparator.comparing((Row r) -> !r.x().nativeOs())      // native OS first
                        .thenComparingInt(r -> r.verdict().sortRank())
                        .thenComparing(r -> r.app().category())
                        .thenComparing(r -> r.app().appName()))
                .limit(limit)
                .map(r -> new AppOnComputer(r.app().appName(), r.app().category(), r.x().os(),
                        r.x().verdict(), r.x().caveats()))
                .toList();
    }

    @Override
    public Optional<CompatibilityResult> findCompatibility(String computerId, String appName) {
        Optional<ComputerRow> computer = computers.stream().filter(c -> c.computerId().equals(computerId)).findFirst();
        Optional<AppRow> app = apps.stream().filter(a -> a.appName().equals(appName)).findFirst();
        if (computer.isEmpty() || app.isEmpty()) {
            return Optional.empty();
        }
        String os = computer.get().os();
        int appId = app.get().appId();
        return compatibility.stream()
                .filter(x -> x.computerId().equals(computerId) && x.appId() == appId && x.os().equals(os))
                .findFirst()
                .map(x -> new CompatibilityResult(computerId, appName, x.verdict(), x.detail(), x.upgradePath(),
                        issues.stream()
                                .filter(i -> i.computerId().equals(computerId) && i.appId() == appId && i.os().equals(os))
                                .sorted(Comparator.comparingInt(IssueRow::issueNo))
                                .map(i -> new CompatibilityIssue(i.issueType(), i.component(), i.problem(), i.required(),
                                        i.computerHas(), i.upgradePossible(), i.upgradeNote()))
                                .toList()));
    }

    @Override
    public List<ApplicationSummary> findActiveApplications(String category) {
        return apps.stream()
                .filter(AppRow::active)
                .filter(a -> category == null || a.category().equals(category))
                .sorted(Comparator.comparing(AppRow::category).thenComparing(AppRow::appName))
                .map(a -> new ApplicationSummary(a.appId(), a.appName(), a.category()))
                .toList();
    }

    @Override
    public Set<String> findActiveAppNames(Collection<String> appNames) {
        Set<String> found = new HashSet<>();
        for (AppRow a : apps) {
            if (a.active() && appNames.contains(a.appName())) {
                found.add(a.appName());
            }
        }
        return found;
    }

    @Override
    public boolean computerExists(String computerId) {
        return computers.stream().anyMatch(c -> c.computerId().equals(computerId));
    }

    @Override
    public Optional<String> findComputerIdByModel(String model) {
        return computers.stream().filter(c -> c.model().equalsIgnoreCase(model)).map(ComputerRow::computerId)
                .sorted().findFirst();
    }

    @Override
    public Optional<ComputerSummary> findComputer(String computerId) {
        return computers.stream().filter(c -> c.computerId().equals(computerId)).findFirst().map(this::summary);
    }

    @Override
    public Optional<Integer> findAppIdByName(String appName) {
        return apps.stream().filter(a -> a.appName().equalsIgnoreCase(appName)).map(AppRow::appId)
                .min(Comparator.naturalOrder());
    }

    @Override
    public Optional<CatalogueApp> findApp(int appId) {
        AppRow app = appsById.get(appId);
        if (app == null) {
            return Optional.empty();
        }
        List<AppRequirementRow> requirements = appRequirements.stream().filter(r -> r.appId() == appId)
                .map(AppReqRow::toRow).sorted(Comparator.comparing(AppRequirementRow::os)).toList();
        return Optional.of(new CatalogueApp(app.appId(), app.appName(), app.category(), app.active(), requirements));
    }
}
