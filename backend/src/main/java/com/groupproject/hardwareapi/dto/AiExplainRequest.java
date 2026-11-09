package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * What to explain: what the person asked for ({@code needs}) and the recommended system ({@code system}), both as
 * short lines of plain text that the page builds from the recommendation it is showing.
 * {@code kind} is {@code build} (a PC to build) or {@code computer} (a pre-built one). The size limits keep a request
 * small, because each one is sent on to the AI service.
 */
public record AiExplainRequest(
        @NotBlank(message = "kind is required")
        @Pattern(regexp = "build|computer", message = "must be build or computer") String kind,
        @Size(max = 20, message = "send at most 20 needs")
        List<@NotBlank(message = "needs can't be blank")
             @Size(max = 200, message = "each need must be at most 200 characters") String> needs,
        @NotEmpty(message = "describe the system")
        @Size(max = 40, message = "send at most 40 lines")
        List<@NotBlank(message = "lines can't be blank")
             @Size(max = 400, message = "each line must be at most 400 characters") String> system) {
}
