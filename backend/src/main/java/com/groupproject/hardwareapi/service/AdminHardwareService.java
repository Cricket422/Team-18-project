package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.HardwareEntry;
import com.groupproject.hardwareapi.dto.HardwareExport;
import com.groupproject.hardwareapi.dto.HardwareOptions;
import com.groupproject.hardwareapi.dto.SubmissionDetail;
import com.groupproject.hardwareapi.dto.SubmissionPage;

import java.util.Set;

/**
 * Admins proposing new computers for the catalogue. Entries move draft -> approved -> imported:
 * <ul>
 *   <li>a draft can be saved incomplete; its issues are listed every time it's shown;</li>
 *   <li>approving is refused (422) while there are any issues;</li>
 *   <li>editing an approved entry puts it back to draft, so it must pass again;</li>
 *   <li>approved entries go to the pipeline in the export file, which checks them again before importing;</li>
 *   <li>once the catalogue has the model, the entry shows as imported (checked whenever entries are read), and
 *       can no longer be changed or deleted.</li>
 * </ul>
 * Every change is written to the audit log.
 */
public interface AdminHardwareService {

    SubmissionPage list(Set<String> statuses, int limit, int offset);

    /** @throws com.groupproject.hardwareapi.exception.NotFoundException if there's no such submission */
    SubmissionDetail get(long submissionId);

    SubmissionDetail create(long adminId, HardwareEntry entry);

    SubmissionDetail update(long adminId, long submissionId, HardwareEntry entry);

    /** @throws com.groupproject.hardwareapi.exception.EntryNotReadyException (422) if it has issues */
    SubmissionDetail approve(long adminId, long submissionId);

    void delete(long adminId, long submissionId);

    HardwareExport export(long adminId);

    HardwareOptions options();
}
