package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.dto.PcPartPage;
import com.groupproject.hardwareapi.service.BuildService;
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
import java.util.Locale;

/**
 * "Build your own PC": search the PC parts (CPUs, motherboards, RAM, graphics cards, power supplies, cases, coolers
 * and storage), optionally checked against the parts already picked. No login needed.
 */
@RestController
@RequestMapping("/api/pc-parts")
public class PcPartController {

    private final BuildService buildService;

    public PcPartController(BuildService buildService) {
        this.buildService = buildService;
    }

    /**
     * Parts of one type. {@code q} narrows by maker and name (every word must match). Give the IDs of parts already
     * picked (same names as POST /api/pc-builds/check) and each result says whether it fits them; ones that won't
     * work are left out unless showAll=true.
     * Example: GET /api/pc-parts?type=motherboard&amp;q=b650&amp;cpu=4dcfffec-423b-4052-8aca-db6c0f84bb43
     */
    @GetMapping
    public PcPartPage search(
            @RequestParam(name = "type") @NotBlank(message = "type (the kind of part) must not be blank")
            @Pattern(regexp = "(?i)cpu|motherboard|ram|gpu|psu|case|cooler|storage",
                    message = "type must be cpu, motherboard, ram, gpu, psu, case, cooler or storage") String type,
            @RequestParam(name = "q", required = false)
            @Size(max = 60, message = "q must be at most 60 characters") String q,
            @RequestParam(name = "limit", defaultValue = "20")
            @Min(value = 1, message = "limit must be at least 1")
            @Max(value = 50, message = "limit must be at most 50") int limit,
            @RequestParam(name = "offset", defaultValue = "0")
            @Min(value = 0, message = "offset must be at least 0")
            @Max(value = 10000, message = "offset must be at most 10000") int offset,
            @RequestParam(name = "showAll", defaultValue = "false") boolean showAll,
            @RequestParam(name = "cpu", required = false) String cpu,
            @RequestParam(name = "motherboard", required = false) String motherboard,
            @RequestParam(name = "ram", required = false)
            @Size(max = 4, message = "at most 4 RAM kits") List<String> ram,
            @RequestParam(name = "gpu", required = false) String gpu,
            @RequestParam(name = "psu", required = false) String psu,
            @RequestParam(name = "case", required = false) String pcCase,
            @RequestParam(name = "cooler", required = false) String cooler,
            @RequestParam(name = "storage", required = false)
            @Size(max = 12, message = "at most 12 drives") List<String> storage) {
        BuildRequest chosen = new BuildRequest(cpu, motherboard, ram, gpu, psu, pcCase, cooler, storage);
        return buildService.search(type.toLowerCase(Locale.ROOT), q, chosen, showAll, limit, offset);
    }

    /** One part, by its ID. Example: GET /api/pc-parts/4dcfffec-423b-4052-8aca-db6c0f84bb43 */
    @GetMapping("/{partId}")
    public PcPart get(@PathVariable("partId") String partId) {
        return buildService.get(partId);
    }
}
