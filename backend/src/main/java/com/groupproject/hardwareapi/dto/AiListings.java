package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * What the AI's web search found. {@code sources} are the pages the search returned (title is usually the shop's
 * domain), {@code suggestionsHtml} is the "Search Suggestions" widget that Google's terms say must be shown next to
 * the results (it can be empty), and {@code searches} are the queries that were run.
 */
public record AiListings(String summary, List<Source> sources, String suggestionsHtml, List<String> searches) {

    /** One page found by the search. */
    public record Source(String title, String url) {
    }
}
