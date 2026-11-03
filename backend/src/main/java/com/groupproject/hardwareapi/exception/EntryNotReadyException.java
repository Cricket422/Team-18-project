package com.groupproject.hardwareapi.exception;

import com.groupproject.hardwareapi.dto.EntryIssue;

import java.util.List;

/** A hardware entry can't be approved because it still has issues (sent as 422 with the list). */
public class EntryNotReadyException extends RuntimeException {

    private final List<EntryIssue> issues;

    public EntryNotReadyException(List<EntryIssue> issues) {
        super("This entry can't be approved yet: fix the " + issues.size() + " issue(s) listed");
        this.issues = issues;
    }

    public List<EntryIssue> getIssues() {
        return issues;
    }
}
