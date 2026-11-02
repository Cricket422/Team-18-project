package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.FeedbackDao;
import com.groupproject.hardwareapi.dao.UserDao;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import com.groupproject.hardwareapi.dto.FeedbackRequest;
import com.groupproject.hardwareapi.dto.FeedbackView;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.FeedbackRow;
import com.groupproject.hardwareapi.model.NewFeedback;
import com.groupproject.hardwareapi.model.UserAccount;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FeedbackServiceImpl implements FeedbackService {

    private final FeedbackDao feedback;
    private final CatalogueDao catalogue;
    private final UserDao users;

    public FeedbackServiceImpl(FeedbackDao feedback, CatalogueDao catalogue, UserDao users) {
        this.feedback = feedback;
        this.catalogue = catalogue;
        this.users = users;
    }

    @Override
    public FeedbackView submit(Long userId, FeedbackRequest r) {
        if (r.computerId() != null && !catalogue.computerExists(r.computerId())) {
            throw new InvalidFieldException("computerId", "no computer with id '" + r.computerId() + "'");
        }
        Integer appId = null;
        if (r.appName() != null) {
            ApplicationSummary app = appsBy(ApplicationSummary::appName).get(r.appName());
            if (app == null) {
                throw new InvalidFieldException("appName", "no app called '" + r.appName()
                        + "' (use a name from GET /api/applications)");
            }
            appId = app.appId();
        }
        if (r.os() != null && appId == null) {
            throw new InvalidFieldException("os", "give appName too: a verdict is for one app on one OS");
        }
        String contactEmail = userId == null ? r.contactEmail() : null;   // logged in: we already have their email
        FeedbackRow row = feedback.create(new NewFeedback(userId, contactEmail, r.category(), r.computerId(), appId,
                r.os(), r.subject(), r.message(), r.pageUrl()));
        return view(row);
    }

    @Override
    public List<FeedbackView> sentBy(long userId) {
        return feedback.findByUser(userId).stream().map(this::view).toList();
    }

    @Override
    public FeedbackView sentBy(long userId, long feedbackId) {
        return feedback.find(feedbackId)
                .filter(f -> Objects.equals(f.userId(), userId))      // someone else's report looks like no report
                .map(this::view)
                .orElseThrow(() -> new NotFoundException("You haven't sent feedback with id " + feedbackId));
    }

    private FeedbackView view(FeedbackRow f) {
        String appName = f.appId() == null ? null
                : appsBy(ApplicationSummary::appId).getOrDefault(f.appId(), RETIRED_APP).appName();
        List<FeedbackView.Reply> replies = feedback.findComments(f.feedbackId(), false).stream()
                .map(c -> new FeedbackView.Reply(
                        users.findById(c.authorId()).map(UserAccount::displayName).orElse("Admin"),
                        c.body(), c.createdAt()))
                .toList();
        return new FeedbackView(f.feedbackId(), f.category(), f.subject(), f.message(), f.computerId(), appName,
                f.os(), f.status(), f.createdAt(), f.updatedAt(), f.resolvedAt(), replies);
    }

    private static final ApplicationSummary RETIRED_APP = new ApplicationSummary(0, null, null);

    private <K> Map<K, ApplicationSummary> appsBy(Function<ApplicationSummary, K> key) {
        return catalogue.findActiveApplications(null).stream()
                .collect(Collectors.toMap(key, Function.identity(), (a, b) -> a));
    }
}
