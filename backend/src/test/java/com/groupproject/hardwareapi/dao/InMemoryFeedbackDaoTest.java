package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;

/** Runs the shared feedback checks against {@link InMemoryFeedbackDao}. */
@UnitTest
class InMemoryFeedbackDaoTest extends FeedbackDaoContractTest {

    private FeedbackDao dao;
    private long nextUser = 1;

    @BeforeEach
    void setUp() {
        dao = new InMemoryFeedbackDao();
    }

    @Override
    protected FeedbackDao dao() {
        return dao;
    }

    @Override
    protected long newUser() {
        return nextUser++;
    }

    @Override
    protected long newAdmin() {
        return nextUser++;
    }
}
