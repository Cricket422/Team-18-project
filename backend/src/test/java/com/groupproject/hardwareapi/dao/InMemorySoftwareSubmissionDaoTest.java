package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;

/** Runs the shared software submission checks against {@link InMemorySoftwareSubmissionDao}. */
@UnitTest
class InMemorySoftwareSubmissionDaoTest extends SoftwareSubmissionDaoContractTest {

    private SoftwareSubmissionDao dao;
    private long nextUser = 1;

    @BeforeEach
    void setUp() {
        dao = new InMemorySoftwareSubmissionDao();
    }

    @Override
    protected SoftwareSubmissionDao dao() {
        return dao;
    }

    @Override
    protected long newAdmin() {
        return nextUser++;
    }
}
