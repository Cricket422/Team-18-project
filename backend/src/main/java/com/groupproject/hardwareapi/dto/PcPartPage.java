package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * One page of PC parts search results.
 *
 * @param total   how many parts matched in all (after leaving out ones that won't work, unless showAll was asked)
 * @param limit   the page size asked for
 * @param offset  how many results were skipped before this page
 * @param items   parts that fit first, then ones with notes, then (with showAll) ones that won't work; each group
 *                by maker and name
 */
public record PcPartPage(int total, int limit, int offset, List<PcPartMatch> items) {
}
