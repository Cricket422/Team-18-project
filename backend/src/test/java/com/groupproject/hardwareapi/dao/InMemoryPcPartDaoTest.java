package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;

/** Runs the shared PC part checks against the in-memory implementation. */
@UnitTest
class InMemoryPcPartDaoTest extends PcPartDaoContractTest {

    private final PcPartDao dao = new InMemoryPcPartDao();

    @Override
    protected PcPartDao dao() {
        return dao;
    }
}
