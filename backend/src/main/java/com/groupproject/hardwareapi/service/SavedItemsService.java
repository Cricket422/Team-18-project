package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.MyAppsCheck;
import com.groupproject.hardwareapi.dto.SaveComputerRequest;
import com.groupproject.hardwareapi.dto.SavedApp;
import com.groupproject.hardwareapi.dto.SavedComputer;
import com.groupproject.hardwareapi.dto.UpdateComputerRequest;

import java.util.List;

/**
 * "My computers" and "My software". Every method acts on one user's own items; an ID belonging to someone else
 * gives NotFoundException (404), exactly like an ID that doesn't exist.
 */
public interface SavedItemsService {

    /** Most computers one user can save. */
    int MAX_COMPUTERS = 20;

    /** The result of saving something that may already have been saved. */
    record Saved<T>(T item, boolean created) { }

    List<SavedComputer> computers(long userId);

    SavedComputer computer(long userId, long userComputerId);

    /**
     * Saves a computer. The user's first computer is always primary. Each model is saved once per user: saving one
     * that's already saved returns it unchanged (created = false), so a retried request can't make a duplicate.
     * Throws InvalidFieldException (400) for an unknown computer ID or when the user already has
     * {@value #MAX_COMPUTERS}.
     */
    Saved<SavedComputer> addComputer(long userId, SaveComputerRequest request);

    SavedComputer updateComputer(long userId, long userComputerId, UpdateComputerRequest request);

    SavedComputer makePrimary(long userId, long userComputerId);

    void removeComputer(long userId, long userComputerId);

    List<SavedApp> apps(long userId);

    /** Saves an app by its exact name. Already saved is fine (created = false). Unknown names: 400. */
    Saved<SavedApp> addApp(long userId, String appName);

    void removeApp(long userId, int appId);

    /**
     * Checks every saved app against one saved computer (null = the primary one), allowing for the user's RAM and
     * storage upgrades. 404 if the user has no such computer, or none at all.
     */
    MyAppsCheck check(long userId, Long userComputerId);
}
