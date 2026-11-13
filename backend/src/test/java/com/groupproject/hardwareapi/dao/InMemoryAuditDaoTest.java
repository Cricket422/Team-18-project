package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;

/** Runs the shared audit-log checks against {@link InMemoryAuditDao}. */
@UnitTest
class InMemoryAuditDaoTest extends AuditDaoContractTest {

    private AuditDao dao;
    private long nextUser = 1;

    @BeforeEach
    void setUp() {
        dao = new InMemoryAuditDao();
    }

    @Override
    protected AuditDao dao() {
        return dao;
    }

    @Override
    protected long newAdmin() {
        return nextUser++;
    }

    @Override
    protected long newUser() {
        return nextUser++;
    }

    @Override
    protected void eraseUser(long userId) {
        // the in-memory log doesn't check
    }
}
