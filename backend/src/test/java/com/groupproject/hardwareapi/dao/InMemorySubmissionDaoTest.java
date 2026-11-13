package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;

/** Runs the shared submission checks against {@link InMemorySubmissionDao}. */
@UnitTest
class InMemorySubmissionDaoTest extends SubmissionDaoContractTest {

    private SubmissionDao dao;
    private long nextUser = 1;

    @BeforeEach
    void setUp() {
        dao = new InMemorySubmissionDao();
    }

    @Override
    protected SubmissionDao dao() {
        return dao;
    }

    @Override
    protected long newAdmin() {
        return nextUser++;
    }
}
