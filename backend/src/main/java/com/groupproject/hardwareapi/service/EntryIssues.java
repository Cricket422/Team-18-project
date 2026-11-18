package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.EntryIssue;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Collects the issues an admin's entry has (hardware or software), with helpers for the common checks. */
final class EntryIssues {

    final List<EntryIssue> list = new ArrayList<>();

    void add(String field, String message) {
        list.add(new EntryIssue(field, message));
    }

    void text(String field, String value, int min, int max) {
        if (value == null) {
            add(field, "is required");
        } else if (value.length() < min || value.length() > max) {
            add(field, "must be " + min + " to " + max + " characters");
        }
    }

    void oneOf(String field, String value, Set<String> allowed) {
        if (value == null) {
            add(field, "is required");
        } else if (!allowed.contains(value)) {
            add(field, "must be one of " + allowed.stream().sorted().toList());
        }
    }

    void range(String field, BigDecimal value, String min, String max, boolean required) {
        if (value == null) {
            if (required) {
                add(field, "is required");
            }
        } else if (value.compareTo(new BigDecimal(min)) < 0 || value.compareTo(new BigDecimal(max)) > 0) {
            add(field, "must be " + min + " to " + max);
        }
    }

    void link(String field, String value) {
        if (value == null) {
            add(field, "is required (a link to where the figures came from)");
            return;
        }
        try {
            URI uri = new URI(value);
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null) {
                add(field, "must be an http(s) link");
            }
        } catch (Exception ex) {
            add(field, "must be an http(s) link");
        }
    }
}
