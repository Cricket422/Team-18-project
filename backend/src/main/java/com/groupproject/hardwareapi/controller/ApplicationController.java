package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.service.ApplicationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Feeds the website's software picker, so users can only choose names the recommendation endpoint knows. */
@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    /** GET /api/applications, or GET /api/applications?category=Gaming */
    @GetMapping
    public List<ApplicationSummary> list(@RequestParam(name = "category", required = false) String category) {
        return applicationService.listApplications(category);
    }
}
