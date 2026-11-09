package com.groupproject.hardwareapi.dao;

import org.junit.jupiter.api.BeforeEach;

/** Runs the shared saved-build checks against {@link InMemorySavedBuildDao}. */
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
