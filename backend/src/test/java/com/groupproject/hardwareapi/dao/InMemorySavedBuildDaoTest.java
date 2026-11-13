package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;

/** Runs the shared saved-build checks against {@link InMemorySavedBuildDao}. */
@UnitTest
class InMemorySavedBuildDaoTest extends SavedBuildDaoContractTest {

    private SavedBuildDao dao;
    private long nextUser = 1;

    @BeforeEach
    void setUp() {
        dao = new InMemorySavedBuildDao();
    }

    @Override
    protected SavedBuildDao dao() {
        return dao;
    }

    @Override
    protected long newUser() {
        return nextUser++;
    }
}
