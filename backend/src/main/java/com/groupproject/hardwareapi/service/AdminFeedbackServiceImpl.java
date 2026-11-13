package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.FeedbackDao;
import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dto.AdminCommentRequest;
import com.groupproject.hardwareapi.dto.AdminFeedbackDetail;
import com.groupproject.hardwareapi.dto.AdminFeedbackPage;
import com.groupproject.hardwareapi.dto.AdminFeedbackSummary;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.PersonRef;
import com.groupproject.hardwareapi.dto.UpdateFeedbackRequest;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.FeedbackFilter;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.UserAccount;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class AdminFeedbackServiceImpl implements AdminFeedbackService {

    private final FeedbackDao feedback;
    private final UserDao users;
    private final CatalogueDao catalogue;

    public AdminFeedbackServiceImpl(FeedbackDao feedback, UserDao users, CatalogueDao catalogue) {
        this.feedback = feedback;
        this.users = users;
        this.catalogue = catalogue;
    }

    @Override
    public AdminFeedbackPage queue(FeedbackFilter filter) {
        Lookups lookups = new Lookups();
        List<AdminFeedbackSummary> items = feedback.search(filter).stream()
                .map(f -> new AdminFeedbackSummary(f.feedbackId(), f.category(), f.subject(), f.status(), f.priority(),
                        lookups.sender(f), lookups.person(f.assignedAdminId()), f.computerId(), lookups.app(f.appId()),
                        f.os(), feedback.countComments(f.feedbackId()), f.createdAt(), f.updatedAt(),
                        f.privacyCheckNeeded()))
                .toList();
        return new AdminFeedbackPage(feedback.count(filter), filter.limit(), filter.offset(), items);
    }

    @Override
    public AdminFeedbackDetail detail(long feedbackId) {
        return describe(find(feedbackId));
    }

    @Override
    public AdminFeedbackDetail update(long feedbackId, UpdateFeedbackRequest request) {
        FeedbackRow current = find(feedbackId);
        if (request.subject() != null || request.message() != null) {
            feedback.updateText(feedbackId, Objects.requireNonNullElse(request.subject(), current.subject()),
                    Objects.requireNonNullElse(request.message(), current.message()));
        }
        if (request.privacyChecked() != null) {
            feedback.setPrivacyCheckNeeded(feedbackId, !request.privacyChecked());
        }
        if (request.status() != null || request.priority() != null) {
            String status = Objects.requireNonNullElse(request.status(), current.status());
            String priority = Objects.requireNonNullElse(request.priority(), current.priority());
            feedback.updateStatusAndPriority(feedbackId, status, priority);
        }
        return detail(feedbackId);
    }

    @Override
    public AdminFeedbackDetail editComment(long feedbackId, long commentId, String body) {
        find(feedbackId);
        boolean onThisReport = feedback.findComments(feedbackId, true).stream().anyMatch(c -> c.commentId() == commentId);
        if (!onThisReport) {
            throw new NotFoundException("No comment " + commentId + " on feedback " + feedbackId);
        }
        feedback.updateCommentBody(commentId, body);
        return detail(feedbackId);
    }

    @Override
    public AdminFeedbackDetail assign(long feedbackId, long adminId) {
        find(feedbackId);
        boolean isActiveAdmin = users.findById(adminId)
                .filter(u -> u.active() && UserAccount.ROLE_ADMIN.equals(u.role()))
                .isPresent();
        if (!isActiveAdmin) {
            throw new InvalidFieldException("adminId", "account " + adminId + " isn't an active admin");
        }
        return describe(feedback.setAssignee(feedbackId, adminId).orElseThrow(() -> notFound(feedbackId)));
    }

    @Override
    public AdminFeedbackDetail unassign(long feedbackId) {
        return describe(feedback.setAssignee(feedbackId, null).orElseThrow(() -> notFound(feedbackId)));
    }

    @Override
    public AdminFeedbackDetail comment(long feedbackId, long authorId, AdminCommentRequest request) {
        find(feedbackId);
        feedback.addComment(feedbackId, authorId, request.body(), request.isInternal());
        return detail(feedbackId);
    }

    // ------------------------------------------------------------------ helpers

    private FeedbackRow find(long feedbackId) {
        return feedback.find(feedbackId).orElseThrow(() -> notFound(feedbackId));
    }

    private static NotFoundException notFound(long feedbackId) {
        return new NotFoundException("No feedback with id " + feedbackId);
    }

    private AdminFeedbackDetail describe(FeedbackRow f) {
        Lookups lookups = new Lookups();
        List<AdminFeedbackDetail.Comment> comments = feedback.findComments(f.feedbackId(), true).stream()
                .map(c -> new AdminFeedbackDetail.Comment(c.commentId(), lookups.person(c.authorId()), c.body(),
                        c.internal(), c.createdAt()))
                .toList();
        return new AdminFeedbackDetail(f.feedbackId(), f.category(), f.subject(), f.message(), f.status(),
                f.priority(), lookups.sender(f), lookups.person(f.assignedAdminId()), f.computerId(),
                lookups.app(f.appId()), f.os(), f.pageUrl(), f.createdAt(), f.updatedAt(), f.resolvedAt(),
                f.privacyCheckNeeded(), comments);
    }

    /** Looks up people and app names once per request, however many rows mention them. */
    private final class Lookups {
        private final Map<Long, PersonRef> people = new HashMap<>();
        private Map<Integer, String> appNames;

        PersonRef person(Long userId) {
            if (userId == null) {
                return null;
            }
            return people.computeIfAbsent(userId, id -> users.findById(id)
                    .map(u -> new PersonRef(u.userId(), u.displayName(), u.email()))
                    .orElse(new PersonRef(id, null, null)));
        }

        PersonRef sender(FeedbackRow f) {
            if (f.userId() != null) {
                return person(f.userId());
            }
            return new PersonRef(null, null, f.contactEmail());
        }

        String app(Integer appId) {
            if (appId == null) {
                return null;
            }
            if (appNames == null) {
                appNames = catalogue.findActiveApplications(null).stream()
                        .collect(Collectors.toMap(ApplicationSummary::appId, ApplicationSummary::appName, (a, b) -> a));
            }
            return appNames.get(appId);
        }
    }
}
