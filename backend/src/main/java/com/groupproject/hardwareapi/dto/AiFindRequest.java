package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Ask the AI service to search the web for shops that sell one product. {@code kind} is {@code part} (a computer
 * part) or {@code computer} (a pre-built one). Kept short because it is sent on to the AI service.
 */
public record AiFindRequest(
        @NotBlank(message = "kind is required")
        @Pattern(regexp = "part|computer", message = "must be part or computer") String kind,
        @NotBlank(message = "product is required")
        @Size(max = 150, message = "product must be at most 150 characters") String product) {
}
