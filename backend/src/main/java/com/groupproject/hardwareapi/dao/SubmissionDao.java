package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.exception.DuplicateModelException;
import com.groupproject.hardwareapi.model.SubmissionRow;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Hardware submissions (app.hardware_submission). Model names are unique, ignoring case.
 * {@link SqlSubmissionDao} and {@link InMemorySubmissionDao}, checked against each other by SubmissionDaoContractTest.
 */
public interface SubmissionDao {

    /** Stores a new draft. @throws DuplicateModelException if another submission has this model name */
    SubmissionRow create(String model, String entryJson, long adminId);

    Optional<SubmissionRow> find(long submissionId);

    /** Submissions with these statuses (empty = all), most recently changed first. */
    List<SubmissionRow> list(Set<String> statuses, int limit, int offset);

    int count(Set<String> statuses);

    /**
     * Replaces the entry and puts the submission back to draft (clearing any approval). Imported submissions are
     * left alone. Empty if there's no such submission or it's imported.
     *
     * @throws DuplicateModelException if another submission has this model name
     */
    Optional<SubmissionRow> update(long submissionId, String model, String entryJson, long adminId);

    /** Marks a draft approved. Empty if there's no such draft. */
    Optional<SubmissionRow> approve(long submissionId, long adminId);

    /** Marks an approved submission imported as this catalogue computer. Empty if it wasn't approved. */
    Optional<SubmissionRow> markImported(long submissionId, String computerId);

    /** Deletes a draft or approved submission. False if there's no such submission or it's imported. */
    boolean delete(long submissionId);
}
