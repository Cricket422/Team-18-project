package com.groupproject.hardwareapi.dao;

/** Runs the shared PC part checks against the in-memory implementation. */
class InMemoryPcPartDaoTest extends PcPartDaoContractTest {

    private final PcPartDao dao = new InMemoryPcPartDao();

    @Override
    protected PcPartDao dao() {
        return dao;
    }
}
