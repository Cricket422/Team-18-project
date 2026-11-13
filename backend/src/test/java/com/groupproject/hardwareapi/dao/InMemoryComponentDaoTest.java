package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;

/** Runs the shared component checks against the in-memory implementation. */
@UnitTest
class InMemoryComponentDaoTest extends ComponentDaoContractTest {

    private final ComponentDao dao = new InMemoryComponentDao();

    @Override
    protected ComponentDao dao() {
        return dao;
    }
}
