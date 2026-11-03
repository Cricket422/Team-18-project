package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.UpgradeAdvice;

/** Suggests CPU/GPU upgrades so a computer can run an app. */
public interface UpgradeService {

    /**
     * @param target "minimum" (just runs it) or "recommended" (runs it well)
     * Throws NotFoundException for an unknown computer or app.
     */
    UpgradeAdvice advise(String computerId, String appName, String target, int limit);
}
