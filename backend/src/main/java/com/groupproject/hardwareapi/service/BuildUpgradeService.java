package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.BuildUpgradeAdvice;

/** What to upgrade in a PC build so it runs one app. */
public interface BuildUpgradeService {

    /**
     * For the CPU, graphics, RAM and storage: whether each reaches the app's {@code target} ("minimum" or
     * "recommended") on {@code os}, and if not, up to {@code limit} upgrades that are enough and fit the rest of the
     * build, the least powerful first. The build needs a CPU (400 otherwise); an unknown app is a 400.
     */
    BuildUpgradeAdvice advise(BuildRequest build, String app, String os, String target, int limit);
}
