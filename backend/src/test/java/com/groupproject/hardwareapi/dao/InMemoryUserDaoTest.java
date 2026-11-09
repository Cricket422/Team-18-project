package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;

/** Runs the shared account checks against {@link InMemoryUserDao}. */
@UnitTest
class InMemoryUserDaoTest extends UserDaoContractTest {

    private UserDao dao;

    @BeforeEach
    void setUp() {
        dao = new InMemoryUserDao();
    }

    @Override
    protected UserDao dao() {
        return dao;
    }
}
