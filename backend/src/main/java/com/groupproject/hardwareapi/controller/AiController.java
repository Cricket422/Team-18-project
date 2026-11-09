package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.AiExplainRequest;
import com.groupproject.hardwareapi.dto.AiExplanation;
import com.groupproject.hardwareapi.dto.AiFindRequest;
import com.groupproject.hardwareapi.dto.AiListings;
import com.groupproject.hardwareapi.exception.TooManyRequestsException;
import com.groupproject.hardwareapi.security.RateLimiter;
import com.groupproject.hardwareapi.service.AiExplanationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;

/**
 * The AI-written parts of the site. Public (no login), but each POST needs the CSRF token like any other, and each
 * network address may ask only so many times an hour because every call is sent on to the AI service. Web searches
 * get a lower limit than explanations because they cost more.
 */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiExplanationService ai;
    private final RateLimiter explainLimiter;
    private final RateLimiter searchLimiter;

    public AiController(AiExplanationService ai,
                        @Value("${api.ai.max-per-hour:30}") int maxPerHour,
                        @Value("${api.ai.max-searches-per-hour:10}") int maxSearchesPerHour) {
        this.ai = ai;
        this.explainLimiter = new RateLimiter(maxPerHour, Duration.ofHours(1), Clock.systemUTC());
        this.searchLimiter = new RateLimiter(maxSearchesPerHour, Duration.ofHours(1), Clock.systemUTC());
    }

    /**
     * Example body: {@code {"kind": "build", "needs": ["runs Cyberpunk 2077"], "system": ["CPU: AMD Ryzen 5 9600X"]}}.
     * 400 for an invalid body; 429 after too many requests in an hour; 503 when the AI service isn't set up or can't
     * answer right now.
     */
    @PostMapping("/explain")
    public AiExplanation explain(@Valid @RequestBody AiExplainRequest request, HttpServletRequest req) {
        if (!explainLimiter.tryAcquire("ip:" + req.getRemoteAddr())) {
            throw new TooManyRequestsException("You've asked for a lot of explanations recently. Please try again later.");
        }
        return ai.explain(request);
    }

    /**
     * Example body: {@code {"kind": "part", "product": "AMD Ryzen 5 9600X"}}. Same errors as {@code /explain}.
     */
    @PostMapping("/find-listings")
    public AiListings findListings(@Valid @RequestBody AiFindRequest request, HttpServletRequest req) {
        if (!searchLimiter.tryAcquire("ip:" + req.getRemoteAddr())) {
            throw new TooManyRequestsException("You've searched a lot recently. Please try again later.");
        }
        return ai.findListings(request);
    }
}
