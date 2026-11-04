package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.BuildSoftwareCheck;
import com.groupproject.hardwareapi.dto.BuildSoftwareRequest;
import com.groupproject.hardwareapi.service.BuildService;
import com.groupproject.hardwareapi.service.BuildSoftwareService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Checks a whole PC build. Read-only and public, so (like the recommendations) these need no login or CSRF token. */
@RestController
@RequestMapping("/api/pc-builds")
public class PcBuildController {

    private final BuildService buildService;
    private final BuildSoftwareService softwareService;

    public PcBuildController(BuildService buildService, BuildSoftwareService softwareService) {
        this.buildService = buildService;
        this.softwareService = softwareService;
    }

    /**
     * Every compatibility check the given parts allow, and a verdict. Every part is optional.
     * Example body: {"cpu": "...", "motherboard": "...", "ram": ["..."], "case": "..."}
     */
    @PostMapping("/check")
    public BuildCheckResult check(@Valid @RequestBody BuildRequest build) {
        return buildService.check(build);
    }

    /**
     * What the build can run: every app, or the ones named, at minimum and recommended specs. Needs a CPU.
     * Example body: {"cpu": "...", "gpu": "...", "ram": ["..."], "storage": ["..."], "os": "Windows",
     * "apps": ["Blender"]}
     */
    @PostMapping("/software")
    public BuildSoftwareCheck software(@Valid @RequestBody BuildSoftwareRequest request) {
        return softwareService.check(request);
    }
}
