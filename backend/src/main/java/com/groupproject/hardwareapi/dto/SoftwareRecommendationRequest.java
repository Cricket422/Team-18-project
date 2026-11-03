package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of POST /api/recommendations/by-software (query Q1).
 *
 * <pre>{ "apps": ["Blender", "Steam"], "limit": 5 }</pre>
 *
 * @param apps  exact app names, as listed by GET /api/applications
 * @param limit how many computers to return (optional, default 5)
 */
public record SoftwareRecommendationRequest(
        @NotEmpty(message = "choose at least one app")
        @Size(max = 30, message = "choose at most 30 apps")
        List<@NotBlank(message = "app names can't be blank") String> apps,

        @Min(1) @Max(50)
        Integer limit) {

    public int limitOrDefault() {
        return limit == null ? 5 : limit;
    }
}
