package com.groupproject.hardwareapi.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

/**
 * Body of POST /api/recommendations/by-hardware (query Q4). Every filter is optional:
 * leave it out (or send null / an empty list) for "no preference".
 *
 * <pre>{ "brands": ["Dell", "HP"], "oses": ["Windows"], "formFactors": ["laptop"], "minRamGb": 16,
 *   "minStorageGb": 512, "storageTypes": ["SSD", "NVMe SSD"], "minDisplayIn": 13, "maxDisplayIn": 14.5,
 *   "minBatteryWh": 50, "ports": ["usb-c", "hdmi"], "minWifi": "Wi-Fi 6", "minBluetooth": 5.0 }</pre>
 *
 * Screen and battery filters only match computers that have one, so setting them leaves out desktops
 * (except all-in-ones for the screen). {@code ports} means "must have at least one of each".
 */
public record HardwareSearchRequest(
        List<@NotBlank String> brands,

        List<@NotBlank @Pattern(regexp = "Windows|macOS", message = "must be Windows or macOS") String> oses,

        List<@NotBlank @Pattern(regexp = "laptop|desktop", message = "must be laptop or desktop") String> formFactors,

        @Positive(message = "must be more than 0")
        BigDecimal minRamGb,

        @Positive(message = "must be more than 0")
        BigDecimal minStorageGb,

        List<@NotBlank @Pattern(regexp = STORAGE_TYPES, message = "must be one of SSD, NVMe SSD, eMMC, UFS, HDD, Fusion Drive")
                String> storageTypes,

        @Positive(message = "must be more than 0")
        BigDecimal minDisplayIn,

        @Positive(message = "must be more than 0")
        BigDecimal maxDisplayIn,

        @Positive(message = "must be more than 0")
        BigDecimal minBatteryWh,

        List<@NotBlank @Pattern(regexp = PORTS,
                message = "must be one of usb-c, thunderbolt, usb-a, hdmi, displayport, ethernet, sd-card, headphone")
                String> ports,

        @Pattern(regexp = WIFI, message = "must be Wi-Fi 4, Wi-Fi 5, Wi-Fi 6, Wi-Fi 6E or Wi-Fi 7")
        String minWifi,

        @DecimalMin(value = "1.0", message = "must be at least 1.0")
        @DecimalMax(value = "9.9", message = "must be at most 9.9")
        BigDecimal minBluetooth,

        @Min(1) @Max(50)
        Integer limit) {

    public static final String STORAGE_TYPES = "SSD|NVMe SSD|eMMC|UFS|HDD|Fusion Drive";
    public static final String PORTS = "usb-c|thunderbolt|usb-a|hdmi|displayport|ethernet|sd-card|headphone";
    public static final String WIFI = "Wi-Fi 4|Wi-Fi 5|Wi-Fi 6|Wi-Fi 6E|Wi-Fi 7";
    /** Wi-Fi standards oldest first, so "at least Wi-Fi 6" means "this position or later". */
    public static final List<String> WIFI_ORDER = List.of("Wi-Fi 4", "Wi-Fi 5", "Wi-Fi 6", "Wi-Fi 6E", "Wi-Fi 7");

    /** Null lists become empty lists, so the rest of the code only has one "no filter" case. */
    public HardwareSearchRequest {
        brands = brands == null ? List.of() : brands;
        oses = oses == null ? List.of() : oses;
        formFactors = formFactors == null ? List.of() : formFactors;
        storageTypes = storageTypes == null ? List.of() : storageTypes;
        ports = ports == null ? List.of() : ports.stream().distinct().toList();
    }

    /** The original five filters only. Kept so older code and tests still compile. */
    public HardwareSearchRequest(List<String> brands, List<String> oses, List<String> formFactors, BigDecimal minRamGb,
                                 Integer limit) {
        this(brands, oses, formFactors, minRamGb, null, null, null, null, null, null, null, null, limit);
    }

    /** A screen-size range the wrong way round can never match, so it's rejected (400). */
    @AssertTrue(message = "minDisplayIn must not be more than maxDisplayIn")
    public boolean isDisplayRangeValid() {
        return minDisplayIn == null || maxDisplayIn == null || minDisplayIn.compareTo(maxDisplayIn) <= 0;
    }

    public int limitOrDefault() {
        return limit == null ? 5 : limit;
    }

    /** Position of {@code minWifi} in {@link #WIFI_ORDER} (1 = Wi-Fi 4), or null for no Wi-Fi filter. */
    public Integer minWifiRank() {
        return minWifi == null ? null : WIFI_ORDER.indexOf(minWifi) + 1;
    }
}
