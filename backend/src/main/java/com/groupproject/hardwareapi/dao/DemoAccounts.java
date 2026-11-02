package com.groupproject.hardwareapi.dao;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * The same example accounts (and Sam's saved computers and apps) as docker/initdb/06_test_data.sql, so you can
 * log in straight away in the "in-memory" profile. All use the password {@value #PASSWORD}.
 * For trying the site only; never use these in production.
 */
@Component
@Profile("in-memory")
class DemoAccounts {

    static final String PASSWORD = "demo-password";
    /** BCrypt hash of {@value #PASSWORD} (also used in 06_test_data.sql). */
    static final String PASSWORD_HASH = "$2a$10$hmwGgNB18KfYiv2dPfkxEu8P96PuKXwIs8Y2Qw1idUVeWaGgeWOwG";

    DemoAccounts(InMemoryUserDao users, InMemorySavedItemsDao saved) {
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
    }
}
