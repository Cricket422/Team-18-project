package com.groupproject.hardwareapi.controller;

import com.groupproject.hardwareapi.dto.FeedbackRequest;
import com.groupproject.hardwareapi.dto.FeedbackView;
import com.groupproject.hardwareapi.exception.TooManyRequestsException;
import com.groupproject.hardwareapi.security.AccountPrincipal;
import com.groupproject.hardwareapi.security.CurrentUser;
import com.groupproject.hardwareapi.security.RateLimiter;
import com.groupproject.hardwareapi.service.FeedbackService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

/**
 * Sending feedback (anyone, logged in or not) and following up on it (logged in). Sending needs the CSRF token
 * like every other change; get one from GET /api/auth/csrf.
 */
@RestController
public class FeedbackController {

    private final FeedbackService feedback;
    private final CurrentUser currentUser;
    private final RateLimiter limiter;

    public FeedbackController(FeedbackService feedback, CurrentUser currentUser,
                              @Value("${api.feedback.max-per-hour:10}") int maxPerHour) {
        this.feedback = feedback;
        this.currentUser = currentUser;
        this.limiter = new RateLimiter(maxPerHour, Duration.ofHours(1), Clock.systemUTC());
    }

    /**
     * Sends a report. 201 with the stored report. Logged in, it's linked to your account and you can follow it at
     * /api/me/feedback; logged out, you can leave a contactEmail. Logged in, sending an identical report again within
     * 10 minutes gives 200 with the first one rather than storing it twice (so a retry is safe). 400 for invalid
     * fields or an unknown computer or app; 429 after too many reports in an hour (counted per account, or per
     * network address when logged out).
     */
    @PostMapping("/api/feedback")
    public ResponseEntity<FeedbackView> send(@AuthenticationPrincipal AccountPrincipal me,
                                             @Valid @RequestBody FeedbackRequest body,
                                             HttpServletRequest req, HttpServletResponse res) {
        Long userId = me == null ? null : currentUser.require(me, req, res).userId();
        String who = userId != null ? "user:" + userId : "ip:" + req.getRemoteAddr();
        if (!limiter.tryAcquire(who)) {
            throw new TooManyRequestsException("You've sent a lot of feedback recently. Please try again later.");
        }
        FeedbackService.Sent sent = feedback.submit(userId, body);
        return ResponseEntity.status(sent.created() ? HttpStatus.CREATED : HttpStatus.OK).body(sent.report());
    }

    /** Everything you've sent, newest first, with the admins' replies. */
    @GetMapping("/api/me/feedback")
    public List<FeedbackView> mine(@AuthenticationPrincipal AccountPrincipal me, HttpServletRequest req,
                                   HttpServletResponse res) {
        return feedback.sentBy(currentUser.require(me, req, res).userId());
    }

    /** One report you sent, or 404 (also for someone else's). */
    @GetMapping("/api/me/feedback/{id}")
    public FeedbackView one(@AuthenticationPrincipal AccountPrincipal me, @PathVariable("id") long id,
                            HttpServletRequest req, HttpServletResponse res) {
        return feedback.sentBy(currentUser.require(me, req, res).userId(), id);
    }
}
