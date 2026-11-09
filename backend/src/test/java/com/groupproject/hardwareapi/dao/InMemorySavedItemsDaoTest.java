package com.groupproject.hardwareapi.dao;

import org.junit.jupiter.api.BeforeEach;

/** Runs the shared saved-items checks against {@link InMemorySavedItemsDao}. */
class InMemorySavedItemsDaoTest extends SavedItemsDaoContractTest {

    private SavedItemsDao dao;
    private long nextUser = 1;

    @BeforeEach
    void setUp() {
        dao = new InMemorySavedItemsDao();
    }

    @Override
    protected SavedItemsDao dao() {
        return dao;
    }

    @Override
    protected long newUser() {
        return nextUser++;
    }
}
