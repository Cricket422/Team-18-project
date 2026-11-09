package com.groupproject.hardwareapi.dao;

/** Runs the shared component checks against the in-memory implementation. */
class InMemoryComponentDaoTest extends ComponentDaoContractTest {

    private final ComponentDao dao = new InMemoryComponentDao();

    @Override
    protected ComponentDao dao() {
        return dao;
    }
}
