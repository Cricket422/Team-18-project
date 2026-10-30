package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;

/**
 * Screen, battery, ports and wireless for one computer (catalogue.computer_feature).
 *
 * @param displayIn           built-in screen size in inches; null for desktops without one
 * @param batteryWh           battery capacity in watt-hours (what the battery filter uses); null for desktops
 * @param batteryClaimedHours the manufacturer's own "up to N hours" claim, for reference only (brands measure it
 *                            differently, so it isn't comparable); null if none published
 * @param wifi                "Wi-Fi 4" … "Wi-Fi 7", or null if it has no Wi-Fi
 * @param bluetooth           e.g. 5.1, or null if it has no Bluetooth
 * @param confidence          how sure the data is: high (manufacturer spec), medium (reliable review), low
 */
public record ComputerFeatures(BigDecimal displayIn, BigDecimal batteryWh, BigDecimal batteryClaimedHours, Ports ports,
                               String wifi, BigDecimal bluetooth, String confidence) {

    /**
     * How many of each port the computer has. {@code thunderbolt} counts the USB-C ports that also support
     * Thunderbolt or USB4, so it is never more than {@code usbC}.
     */
    public record Ports(int usbC, int thunderbolt, int usbA, int hdmi, int displayPort, int ethernet, int sdCard,
                        int headphone) {
    }
}
