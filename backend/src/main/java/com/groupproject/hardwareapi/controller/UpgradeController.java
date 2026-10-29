package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.UpgradeAdvice;
import com.groupproject.hardwareapi.service.UpgradeService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Upgrade suggestions for a computer. Its own class so ComputerController stays as it was. */
@RestController
@RequestMapping("/api/computers")
public class UpgradeController {

    private final UpgradeService upgradeService;

    public UpgradeController(UpgradeService upgradeService) {
        this.upgradeService = upgradeService;
    }

    /**
     * Which CPU/GPU to fit so this computer runs an app, least powerful suitable part first.
     * Example: GET /api/computers/C063/upgrades?app=Microsoft%20Flight%20Simulator%202024&amp;target=minimum
     */
    @GetMapping("/{computerId}/upgrades")
    public UpgradeAdvice upgrades(
            @PathVariable("computerId") String computerId,
            @RequestParam(name = "app") @NotBlank(message = "app must not be blank") String app,
            @RequestParam(name = "target", defaultValue = "minimum")
            @Pattern(regexp = "minimum|recommended", message = "target must be minimum or recommended") String target,
            @RequestParam(name = "limit", defaultValue = "5")
            @Min(value = 1, message = "limit must be at least 1")
            @Max(value = 20, message = "limit must be at most 20") int limit) {
        return upgradeService.advise(computerId, app, target, limit);
    }
}
