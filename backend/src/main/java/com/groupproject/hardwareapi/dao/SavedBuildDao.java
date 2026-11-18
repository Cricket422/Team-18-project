package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.BuildChangeRow;
import com.groupproject.hardwareapi.model.BuildEdit;
import com.groupproject.hardwareapi.model.BuildPartRef;
import com.groupproject.hardwareapi.model.SavedBuildRow;

import java.util.List;
import java.util.Optional;

/**
 * A user's saved PC builds (app.saved_build and app.saved_build_part). Like {@link SavedItemsDao}, every method
 * takes the user's ID and only touches that user's builds: another user's build behaves as if it doesn't exist.
 * {@link SqlSavedBuildDao} and {@link InMemorySavedBuildDao}, checked by SavedBuildDaoContractTest. The caller
 * checks the part IDs and types first (the database refuses wrong ones too).
 */
public interface SavedBuildDao {

    /** The user's builds, newest first, each with its parts in build order. */
    List<SavedBuildRow> findBuilds(long userId);

    Optional<SavedBuildRow> findBuild(long userId, long buildId);

    /** Saves a build, and records "created" in its history. */
    SavedBuildRow addBuild(long userId, String name, List<BuildPartRef> parts);

    /**
     * Replaces the name and every part, and records {@code edits} (what changed) in the build's history, all at
     * once. False if the user has no such build (nothing is changed or recorded).
     */
    boolean updateBuild(long userId, long buildId, String name, List<BuildPartRef> parts, List<BuildEdit> edits);

    /**
     * The build's history: the newest save first, and the edits of one save in the order they were recorded (a
     * rename, then parts in build order). Empty if the user has no such build.
     */
    List<BuildChangeRow> findChanges(long userId, long buildId);

    /** False if the user has no such build. */
    boolean removeBuild(long userId, long buildId);

    /** Deletes all of a user's saved builds and their change history (when their account is deleted). How many builds. */
    int deleteAllForUser(long userId);
}
