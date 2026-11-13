package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.SoftwareEntry;
import com.groupproject.hardwareapi.dto.SoftwareExport;
import com.groupproject.hardwareapi.dto.SoftwareOptions;
import com.groupproject.hardwareapi.dto.SoftwareSubmissionDetail;
import com.groupproject.hardwareapi.dto.SoftwareSubmissionPage;

import java.util.Set;

/**
 * Admins proposing new software for the catalogue, or changes to an app already in it. Works like
 * AdminHardwareService: entries move draft -> approved -> imported;
 * <ul>
 *   <li>a draft can be saved incomplete; its issues are listed every time it's shown;</li>
 *   <li>approving is refused (422) while there are any issues;</li>
 *   <li>editing an approved entry puts it back to draft, so it must pass again;</li>
 *   <li>approved entries go to the pipeline in the export file, which checks them again before applying them;</li>
 *   <li>once the catalogue shows the change (a new app's name appears, or an edited app's requirements match the
 *       entry), it shows as imported (checked whenever entries are read) and can no longer be changed or deleted.</li>
 * </ul>
 * Only one open submission per app at a time. Every change is written to the audit log.
 */
public interface AdminSoftwareService {

    SoftwareSubmissionPage list(Set<String> statuses, int limit, int offset);

    /** @throws com.groupproject.hardwareapi.exception.NotFoundException if there's no such submission */
    SoftwareSubmissionDetail get(long submissionId);

    /**
     * An edit entry for this app filled in from the catalogue, to start an edit from. CPU and GPU requirements the
     * site can't match to parts come back as wording (cpuText / gpuText).
     *
     * @throws com.groupproject.hardwareapi.exception.NotFoundException if there's no such app
     */
    SoftwareEntry current(int appId);

    /** @throws com.groupproject.hardwareapi.exception.ConflictException if the app already has an open submission */
    SoftwareSubmissionDetail create(long adminId, SoftwareEntry entry);

    SoftwareSubmissionDetail update(long adminId, long submissionId, SoftwareEntry entry);

    /** @throws com.groupproject.hardwareapi.exception.EntryNotReadyException (422) if it has issues */
    SoftwareSubmissionDetail approve(long adminId, long submissionId);

    void delete(long adminId, long submissionId);

    SoftwareExport export(long adminId);

    SoftwareOptions options();
}
