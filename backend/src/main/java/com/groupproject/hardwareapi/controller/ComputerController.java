package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.service.ComputerService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Questions about one computer. Plain GETs, since the inputs are a single id and a few options. */
@RestController
@RequestMapping("/api/computers")
public class ComputerController {

    private final ComputerService computerService;

    public ComputerController(ComputerService computerService) {
        this.computerService = computerService;
    }

    /**
     * One computer with its full specs: RAM, storage, screen, battery, ports and wireless. 404 if unknown.
     * Example: GET /api/computers/C063
     */
    @GetMapping("/{computerId}")
    public ComputerSummary computer(@PathVariable("computerId") String computerId) {
        return computerService.computer(computerId);
    }

    /**
     * Apps that run on this computer (Q2).
     * Example: GET /api/computers/C063/apps?includeLinux=true&amp;limit=10
     */
    @GetMapping("/{computerId}/apps")
    public List<AppOnComputer> appsRunningOn(
            @PathVariable("computerId") String computerId,
            @RequestParam(name = "includeLinux", defaultValue = "false") boolean includeLinux,
            @RequestParam(name = "limit", defaultValue = "5")
            @Min(value = 1, message = "limit must be at least 1")
            @Max(value = 100, message = "limit must be at most 100") int limit) {
        return computerService.appsRunningOn(computerId, includeLinux, limit);
    }

    /**
     * Whether one app runs on this computer, and which parts fall short if not (Q3).
     * Example: GET /api/computers/C063/compatibility?app=Blender
     */
    @GetMapping("/{computerId}/compatibility")
    public CompatibilityResult compatibility(
            @PathVariable("computerId") String computerId,
            @RequestParam(name = "app") @NotBlank(message = "app must not be blank") String app) {
        return computerService.compatibility(computerId, app);
    }
}
