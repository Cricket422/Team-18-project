package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.dto.PcPart;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Read-only access to the PC parts for "build your own PC" (catalogue.part and the table for each type).
 * Same pattern as {@link ComponentDao}: {@link SqlPcPartDao} (PostgreSQL) and {@link InMemoryPcPartDao}
 * (sample-pc-parts.json, "in-memory" profile), checked against each other by PcPartDaoContractTest.
 */
public interface PcPartDao {

    /**
     * The parts with these IDs, including retired ones (a saved build may still use them), keyed by ID. IDs that
     * don't exist, or aren't UUIDs, are left out. Lists inside a part (a case's board sizes, a cooler's sockets) are
     * in plain character order.
     */
    Map<String, PcPart> findParts(Collection<String> partIds);

    /**
     * Active parts of one type ("cpu", "motherboard", ... see {@link PcPart#TYPES}) whose maker and name together
     * contain every word (lower case; none = every part), sorted by maker then name in plain character order.
     */
    List<PcPart> searchParts(String partType, List<String> words);
}
