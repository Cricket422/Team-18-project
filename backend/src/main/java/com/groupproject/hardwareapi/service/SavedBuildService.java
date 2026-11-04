package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.BuildChange;
import com.groupproject.hardwareapi.dto.BuildSoftwareCheck;
import com.groupproject.hardwareapi.dto.BuildUpgradeAdvice;
import com.groupproject.hardwareapi.dto.SaveBuildRequest;
import com.groupproject.hardwareapi.dto.SavedBuild;

import java.util.List;

/**
 * A user's saved PC builds. Users only reach their own: another user's build ID is a 404, as if it didn't exist.
 * Bad part IDs are a 400 naming the field, as in the build check.
 */
public interface SavedBuildService {

    int MAX_BUILDS = 20;

    /** Newest first. */
    List<SavedBuild> builds(long userId);

    SavedBuild build(long userId, long buildId);

    SavedBuild add(long userId, SaveBuildRequest request);

    /** Replaces the name and parts, recording what changed in the history (nothing is written if nothing changed). */
    SavedBuild update(long userId, long buildId, SaveBuildRequest request);

    void remove(long userId, long buildId);

    /** What changed in the build and when, newest first: created, renamed, and parts added, removed or replaced. */
    List<BuildChange> history(long userId, long buildId);

    /** What to upgrade in the build to run {@code app}, as POST /api/pc-builds/upgrades. */
    BuildUpgradeAdvice upgrades(long userId, long buildId, String app, String os, String target, int limit);

    /** What the build can run: the user's saved apps, or every app if they haven't saved any. Needs a CPU. */
    BuildSoftwareCheck software(long userId, long buildId, String os);
}
