package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerSummary;

import java.util.List;

/** Answers questions about one computer. */
public interface ComputerService {

    /** One computer with its storage and features. Throws NotFoundException if it doesn't exist. */
    ComputerSummary computer(String computerId);

    /** Apps the computer runs, best first. Throws NotFoundException if the computer doesn't exist. */
    List<AppOnComputer> appsRunningOn(String computerId, boolean includeLinux, int limit);

    /** Whether one app runs on the computer and what fails if not. Throws NotFoundException for an unknown computer or app. */
    CompatibilityResult compatibility(String computerId, String appName);
}
