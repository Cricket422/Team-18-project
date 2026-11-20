package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.SavedItemsDao;
import com.groupproject.hardwareapi.dto.AppCheck;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.MyAppsCheck;
import com.groupproject.hardwareapi.dto.SaveComputerRequest;
import com.groupproject.hardwareapi.dto.SavedApp;
import com.groupproject.hardwareapi.dto.SavedComputer;
import com.groupproject.hardwareapi.dto.UpdateComputerRequest;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.exception.UnknownApplicationsException;
import com.groupproject.hardwareapi.model.SavedAppRow;
import com.groupproject.hardwareapi.model.SavedComputerRow;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SavedItemsServiceImpl implements SavedItemsService {

    private final SavedItemsDao saved;
    private final CatalogueDao catalogue;

    public SavedItemsServiceImpl(SavedItemsDao saved, CatalogueDao catalogue) {
        this.saved = saved;
        this.catalogue = catalogue;
    }

    // ------------------------------------------------------------------ computers

    @Override
    public List<SavedComputer> computers(long userId) {
        return saved.findComputers(userId).stream().map(this::describe).toList();
    }

    @Override
    public SavedComputer computer(long userId, long userComputerId) {
        return describe(ownComputer(userId, userComputerId));
    }

    @Override
    public Saved<SavedComputer> addComputer(long userId, SaveComputerRequest request) {
        if (!catalogue.computerExists(request.computerId())) {
            throw new InvalidFieldException("computerId", "no computer with id '" + request.computerId() + "'");
        }
        List<SavedComputerRow> existing = saved.findComputers(userId);
        Optional<SavedComputerRow> already = sameModel(existing, request.computerId());
        if (already.isPresent()) {
            return new Saved<>(describe(already.get()), false);
        }
        if (existing.size() >= MAX_COMPUTERS) {
            throw new InvalidFieldException("computerId", "you can save at most " + MAX_COMPUTERS + " computers");
        }
        boolean primary = existing.isEmpty() || Boolean.TRUE.equals(request.primary());
        try {
            return new Saved<>(describe(saved.addComputer(userId, request.computerId(), request.nickname(),
                    request.ramGb(), request.storageGb(), primary)), true);
        } catch (DuplicateKeyException e) {
            // the same model saved by another request at the same moment (the database allows it once per user)
            return new Saved<>(describe(sameModel(saved.findComputers(userId), request.computerId()).orElseThrow()),
                    false);
        }
    }

    private static Optional<SavedComputerRow> sameModel(List<SavedComputerRow> rows, String computerId) {
        return rows.stream().filter(r -> r.computerId().equals(computerId)).findFirst();
    }

    @Override
    public SavedComputer updateComputer(long userId, long userComputerId, UpdateComputerRequest request) {
        if (!saved.updateComputer(userId, userComputerId, request.nickname(), request.ramGb(), request.storageGb())) {
            throw computerNotFound(userComputerId);
        }
        return computer(userId, userComputerId);
    }

    @Override
    public SavedComputer makePrimary(long userId, long userComputerId) {
        if (!saved.makePrimary(userId, userComputerId)) {
            throw computerNotFound(userComputerId);
        }
        return computer(userId, userComputerId);
    }

    @Override
    public void removeComputer(long userId, long userComputerId) {
        if (!saved.removeComputer(userId, userComputerId)) {
            throw computerNotFound(userComputerId);
        }
    }

    // ------------------------------------------------------------------ apps

    @Override
    public List<SavedApp> apps(long userId) {
        Map<Integer, ApplicationSummary> byId = activeApps(ApplicationSummary::appId);
        return saved.findApps(userId).stream()
                .filter(a -> byId.containsKey(a.appId()))        // apps since retired from the catalogue are hidden
                .map(a -> describe(a, byId.get(a.appId())))
                .toList();
    }

    @Override
    public Saved<SavedApp> addApp(long userId, String appName) {
        ApplicationSummary app = activeApps(ApplicationSummary::appName).get(appName);
        if (app == null) {
            throw new UnknownApplicationsException(List.of(appName));
        }
        boolean created = saved.addApp(userId, app.appId());
        SavedAppRow row = saved.findApps(userId).stream().filter(a -> a.appId() == app.appId()).findFirst()
                .orElseThrow();
        return new Saved<>(describe(row, app), created);
    }

    @Override
    public void removeApp(long userId, int appId) {
        if (!saved.removeApp(userId, appId)) {
            throw new NotFoundException("You haven't saved an app with id " + appId);
        }
    }

    // ------------------------------------------------------------------ check

    @Override
    public MyAppsCheck check(long userId, Long userComputerId) {
        SavedComputerRow row = userComputerId != null
                ? ownComputer(userId, userComputerId)
                : saved.findComputers(userId).stream().filter(SavedComputerRow::primary).findFirst()
                        .orElseThrow(() -> new NotFoundException("Save a computer first (POST /api/me/computers)"));
        SavedComputer computer = describe(row);

        List<AppCheck> results = apps(userId).stream()
                .map(app -> catalogue.findCompatibility(row.computerId(), app.appName()))
                .flatMap(Optional::stream)
                .map(stock -> UpgradeAdjustments.apply(stock, row.ramGb(), row.storageGb()))
                .toList();
        Map<String, Long> summary = results.stream()
                .collect(Collectors.groupingBy(AppCheck::verdict, LinkedHashMap::new, Collectors.counting()));
        return new MyAppsCheck(computer, summary, results);
    }

    // ------------------------------------------------------------------ helpers

    private SavedComputerRow ownComputer(long userId, long userComputerId) {
        return saved.findComputer(userId, userComputerId).orElseThrow(() -> computerNotFound(userComputerId));
    }

    private static NotFoundException computerNotFound(long userComputerId) {
        return new NotFoundException("You haven't saved a computer with id " + userComputerId);
    }

    private SavedComputer describe(SavedComputerRow row) {
        ComputerSummary c = catalogue.findComputer(row.computerId())
                .orElseThrow(() -> new IllegalStateException("Saved computer missing from catalogue: " + row.computerId()));
        return new SavedComputer(row.userComputerId(), c.computerId(), c.brand(), c.model(), c.year(), c.formFactor(),
                c.os(), row.nickname(), c.ramGb(), Objects.requireNonNullElse(row.ramGb(), c.ramGb()), row.storageGb(),
                row.primary(), row.addedAt());
    }

    private static SavedApp describe(SavedAppRow row, ApplicationSummary app) {
        return new SavedApp(app.appId(), app.appName(), app.category(), row.addedAt());
    }

    private <K> Map<K, ApplicationSummary> activeApps(Function<ApplicationSummary, K> key) {
        return catalogue.findActiveApplications(null).stream()
                .collect(Collectors.toMap(key, Function.identity(), (a, b) -> a));
    }
}
