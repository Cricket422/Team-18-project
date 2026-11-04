package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of POST /api/recommendations/pc-build: suggest a PC to build for these apps.
 *
 * <pre>{ "apps": ["Blender", "Steam"], "target": "recommended", "os": "Windows" }</pre>
 *
 * @param apps    exact app names, as listed by GET /api/applications
 * @param target  "recommended" (the default: run them well) or "minimum" (just run them)
 * @param os      "Windows" (the default) or "Linux"
 * @param brand   "AMD" or "Intel" for one CPU maker only; leave out for one build of each
 * @param newParts true for parts that are still sold new: only CPUs on current platforms (AM4, AM5, LGA 1700,
 *                 LGA 1851). The default, false, allows older platforms too, which suits buying second-hand.
 */
public record PcBuildRecommendationRequest(
        @NotEmpty(message = "choose at least one app")
        @Size(max = 30, message = "choose at most 30 apps")
        List<@NotBlank(message = "app names can't be blank") String> apps,
        @Pattern(regexp = "minimum|recommended", message = "must be minimum or recommended") String target,
        @Pattern(regexp = "Windows|Linux", message = "must be Windows or Linux (a self-built PC can't run macOS)")
        String os,
        @Pattern(regexp = "AMD|Intel", message = "must be AMD or Intel") String brand,
        Boolean newParts) {

    public PcBuildRecommendationRequest {
        target = target == null || target.isBlank() ? "recommended" : target;
        os = os == null || os.isBlank() ? "Windows" : os;
        brand = brand == null || brand.isBlank() ? null : brand;
        newParts = Boolean.TRUE.equals(newParts);
    }

    public boolean onlyNewParts() {
        return newParts;
    }
}
