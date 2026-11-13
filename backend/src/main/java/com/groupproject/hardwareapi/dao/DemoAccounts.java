package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.NewFeedback;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * The same example accounts (with Sam's saved computers, apps and wishlist, and the example feedback) as
 * docker/initdb/06_test_data.sql, so you can log in straight away in the "in-memory" profile. All use the password {@value #PASSWORD}.
 * For trying the site only; never use these in production.
 */
@Component
@Profile("in-memory")
class DemoAccounts {

    static final String PASSWORD = "demo-password";
    /** BCrypt hash of {@value #PASSWORD} (also used in 06_test_data.sql). */
    static final String PASSWORD_HASH = "$2a$10$hmwGgNB18KfYiv2dPfkxEu8P96PuKXwIs8Y2Qw1idUVeWaGgeWOwG";

    DemoAccounts(InMemoryUserDao users, InMemorySavedItemsDao saved, InMemoryFeedbackDao feedback,
                 InMemoryWishlistDao wishlist) {
        var admin = users.create("admin@example.ac.uk", PASSWORD_HASH, "Site admin");
        users.makeAdmin(admin.userId());
        var sam = users.create("sam@example.com", PASSWORD_HASH, "Sam");
        users.create("priya@example.com", PASSWORD_HASH, "Priya");

        // Sam has an EliteDesk 800 G4 he upgraded to 16 GB, an old laptop, and five apps he wants to run
        saved.addComputer(sam.userId(), "C063", "Study PC", new BigDecimal("16"), null, true);
        saved.addComputer(sam.userId(), "C048", "Old work laptop", null, null, false);
        for (int appId : new int[] {53, 7, 69, 65, 111}) {   // Blender, Word, Steam, Docker Desktop, Flight Simulator 2024
            saved.addApp(sam.userId(), appId);
        }

        // Sam's wishlist: a graphics card upgrade, a bigger drive and a case he likes (the last added is listed first)
        wishlist.addItem(sam.userId(), "d2fa0e60-8fa4-4703-a741-ced72bac4e74", "If it ever goes on sale");
        wishlist.addItem(sam.userId(), "00274e77-58c3-4fec-a978-180eaa79bee8", "More space for games");
        wishlist.addItem(sam.userId(), "0000caee-142c-48f6-99be-9c6f4dd18845", null);

        // Feedback: one logged-in report about a verdict (with an internal note and a reply), one anonymous request
        var report = feedback.create(new NewFeedback(sam.userId(), null, "incorrect_result", "C063", 111, "Windows",
                "Flight Simulator verdict looks wrong", "I added a low-profile GPU and it runs fine.", null));
        feedback.create(new NewFeedback(null, "visitor@example.org", "missing_computer", null, null, null,
                "Please add the Dell Latitude 7490", "Very common refurbished model.", null));
        feedback.updateStatusAndPriority(report.feedbackId(), "in_review", "high");
        feedback.setAssignee(report.feedbackId(), admin.userId());
        feedback.addComment(report.feedbackId(), admin.userId(),
                "Verdict is for the stock configuration. Consider letting users record a GPU upgrade.", true);
        feedback.addComment(report.feedbackId(), admin.userId(),
                "Thanks – the result assumes the original graphics. We are looking at adding upgrades.", false);
    }
}
