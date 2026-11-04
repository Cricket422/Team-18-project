package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.BuildCheckResult;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.service.BuildService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Checks a whole PC build. Read-only and public, so (like the recommendations) it needs no login or CSRF token. */
@RestController
@RequestMapping("/api/pc-builds")
public class PcBuildController {

    private final BuildService buildService;

    public PcBuildController(BuildService buildService) {
        this.buildService = buildService;
    }

    /**
     * Every compatibility check the given parts allow, and a verdict. Every part is optional.
     * Example body: {"cpu": "...", "motherboard": "...", "ram": ["..."], "case": "..."}
     */
    @PostMapping("/check")
    public BuildCheckResult check(@Valid @RequestBody BuildRequest build) {
        return buildService.check(build);
    }
}
