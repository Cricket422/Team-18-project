package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.SavedAppRow;
import com.groupproject.hardwareapi.model.SavedComputerRow;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * A user's saved computers (app.user_computer) and apps (app.user_app). Every method takes the user's ID, and
 * only ever touches that user's rows: asking for another user's computer behaves as if it doesn't exist.
 * {@link SqlSavedItemsDao} and {@link InMemorySavedItemsDao}, checked by SavedItemsDaoContractTest.
 */
public interface SavedItemsDao {

    /** The user's computers: the primary one first, then in the order they were added. */
    List<SavedComputerRow> findComputers(long userId);

    Optional<SavedComputerRow> findComputer(long userId, long userComputerId);

    /** Saves a computer. If {@code primary}, it replaces the user's current primary computer. */
    SavedComputerRow addComputer(long userId, String computerId, String nickname, BigDecimal ramGb,
                                 BigDecimal storageGb, boolean primary);

    /** Replaces the nickname and upgrades (null = none / as shipped). False if the user has no such computer. */
    boolean updateComputer(long userId, long userComputerId, String nickname, BigDecimal ramGb, BigDecimal storageGb);

    /** Makes this the user's only primary computer. False if the user has no such computer. */
    boolean makePrimary(long userId, long userComputerId);

    /**
     * Removes a computer. If it was the primary one, the user's oldest remaining computer becomes primary, so anyone
     * with computers always has a primary one. False if the user has no such computer.
     */
    boolean removeComputer(long userId, long userComputerId);

    /** The user's apps, oldest first. */
    List<SavedAppRow> findApps(long userId);

    /** Saves an app. False if it was already saved (nothing changes). */
    boolean addApp(long userId, int appId);

    /** Removes an app. False if it wasn't saved. */
    boolean removeApp(long userId, int appId);

    /** Deletes all of a user's saved computers and apps (when their account is deleted). How many rows went. */
    int deleteAllForUser(long userId);
}
