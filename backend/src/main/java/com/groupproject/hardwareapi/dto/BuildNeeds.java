package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;

/**
 * What the chosen apps need together, at the target level (null = no app states it). Each number is the highest any
 * app asks for, except storage, which adds the apps up and leaves room for the operating system.
 *
 * @param cpuScore  PassMark CPU Mark
 * @param gpuScore  G3D Mark; null when no app needs a graphics card
 * @param why       one line per number saying which app set it
 */
public record BuildNeeds(Integer cpuScore, Integer cpuCores, Integer gpuScore, BigDecimal vramGb, BigDecimal ramGb,
                         BigDecimal storageGb, java.util.List<String> why) {
}
