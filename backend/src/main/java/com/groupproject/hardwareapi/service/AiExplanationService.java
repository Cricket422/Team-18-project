package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AiExplainRequest;
import com.groupproject.hardwareapi.dto.AiExplanation;
import com.groupproject.hardwareapi.dto.AiFindRequest;
import com.groupproject.hardwareapi.dto.AiListings;

/** The AI-written parts of the site: the short "why this suits you" text, and a web search for shops. */
public interface AiExplanationService {

    /**
     * A brief explanation of why the system suits what the person asked for.
     *
     * @throws com.groupproject.hardwareapi.exception.AiUnavailableException when the AI service isn't set up or
     *                                                                         can't answer right now
     */
    AiExplanation explain(AiExplainRequest request);

    /**
     * Searches the web (Gemini with Google Search) for shops selling the product.
     *
     * @throws com.groupproject.hardwareapi.exception.AiUnavailableException when the AI service isn't set up or
     *                                                                         can't answer right now
     */
    AiListings findListings(AiFindRequest request);
}
