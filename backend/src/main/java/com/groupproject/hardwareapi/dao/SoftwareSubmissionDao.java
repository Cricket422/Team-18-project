package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.ConflictException;
import com.groupproject.hardwareapi.model.SoftwareSubmissionRow;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Software submissions (app.software_submission). At most one open (draft or approved) submission per app name,
 * ignoring case. {@link SqlSoftwareSubmissionDao} and {@link InMemorySoftwareSubmissionDao}, checked against each
 * other by SoftwareSubmissionDaoContractTest.
 */
public interface SoftwareSubmissionDao {

    /** Stores a new draft. @throws ConflictException if another open submission has this app name */
    SoftwareSubmissionRow create(String kind, String appName, Integer appId, String entryJson, long adminId);

    Optional<SoftwareSubmissionRow> find(long submissionId);

    /** Submissions with these statuses (empty = all), most recently changed first. */
    List<SoftwareSubmissionRow> list(Set<String> statuses, int limit, int offset);

    int count(Set<String> statuses);

    /**
     * Replaces the entry and puts the submission back to draft. Empty if there's no such submission or it's imported.
     *
     * @throws ConflictException if another open submission has this app name
     */
    Optional<SoftwareSubmissionRow> update(long submissionId, String kind, String appName, Integer appId,
                                           String entryJson, long adminId);

    /** Draft -> approved. Empty unless it's a draft. */
    Optional<SoftwareSubmissionRow> approve(long submissionId, long adminId);

    /** Approved -> imported, recording the catalogue app it is (or became). Empty unless it's approved. */
    Optional<SoftwareSubmissionRow> markImported(long submissionId, int appId);

    /** Deletes a draft or approved submission; false if there's no such submission or it's imported. */
    boolean delete(long submissionId);
}
