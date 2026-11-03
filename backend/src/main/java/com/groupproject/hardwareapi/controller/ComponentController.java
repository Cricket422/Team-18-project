package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.ComponentCheck;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.service.ComponentService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Stand-alone CPUs and GPUs: search for your part, then see how it does with software. */
@RestController
@RequestMapping("/api/components")
public class ComponentController {

    private final ComponentService componentService;

    public ComponentController(ComponentService componentService) {
        this.componentService = componentService;
    }

    /**
     * Search by name. Every word must match, so "rtx 3060" or "i5 8500" both work.
     * Example: GET /api/components?q=rtx%203060&amp;type=gpu
     */
    @GetMapping
    public List<ComponentSummary> search(
            @RequestParam(name = "q") @NotBlank(message = "q (the search text) must not be blank")
            @Size(max = 60, message = "q must be at most 60 characters") String q,
            @RequestParam(name = "type", required = false)
            @Pattern(regexp = "(?i)cpu|gpu", message = "type must be cpu or gpu") String type,
            @RequestParam(name = "limit", defaultValue = "10")
            @Min(value = 1, message = "limit must be at least 1")
            @Max(value = 50, message = "limit must be at most 50") int limit) {
        return componentService.search(q, type, limit);
    }

    /**
     * Every part, for a pick-from-a-list menu (about 500, so no paging): CPUs then GPUs, by brand, then name.
     * Example: GET /api/components/all?type=gpu
     */
    @GetMapping("/all")
    public List<ComponentSummary> listAll(
            @RequestParam(name = "type", required = false)
            @Pattern(regexp = "(?i)cpu|gpu", message = "type must be cpu or gpu") String type) {
        return componentService.listAll(type);
    }

    /** One part. Example: GET /api/components/gpu-rtx-3060 */
    @GetMapping("/{componentId}")
    public ComponentSummary get(@PathVariable("componentId") String componentId) {
        return componentService.get(componentId);
    }

    /**
     * How this part does with software on one OS: every app, or just the ones named.
     * Example: GET /api/components/gpu-rtx-3060/software?os=Windows&amp;app=Blender&amp;app=Steam
     */
    @GetMapping("/{componentId}/software")
    public ComponentCheck software(
            @PathVariable("componentId") String componentId,
            @RequestParam(name = "os", defaultValue = "Windows")
            @Pattern(regexp = "Windows|macOS|Linux", message = "os must be Windows, macOS or Linux") String os,
            @RequestParam(name = "app", required = false)
            @Size(max = 30, message = "choose at most 30 apps") List<String> apps) {
        return componentService.checkSoftware(componentId, os, apps == null ? List.of() : apps);
    }
}
