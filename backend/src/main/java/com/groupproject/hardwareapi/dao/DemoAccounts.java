package com.groupproject.hardwareapi.dao;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The same example accounts as docker/initdb/06_test_data.sql, so you can log in straight away in the "in-memory"
 * profile. Both use the password {@value #PASSWORD}. For trying the site only; never use these in production.
 */
@Component
@Profile("in-memory")
class DemoAccounts {

    static final String PASSWORD = "demo-password";
    /** BCrypt hash of {@value #PASSWORD} (also used in 06_test_data.sql). */
    static final String PASSWORD_HASH = "$2a$10$hmwGgNB18KfYiv2dPfkxEu8P96PuKXwIs8Y2Qw1idUVeWaGgeWOwG";

    DemoAccounts(InMemoryUserDao users) {
        var admin = users.create("admin@example.ac.uk", PASSWORD_HASH, "Site admin");
        users.makeAdmin(admin.userId());
        users.create("sam@example.com", PASSWORD_HASH, "Sam");
        users.create("priya@example.com", PASSWORD_HASH, "Priya");
    }
}
