package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;

/** Runs the shared DAO checks against the in-memory implementation. No database needed. */
@UnitTest
class InMemoryCatalogueDaoTest extends CatalogueDaoContractTest {

    private final CatalogueDao dao = new InMemoryCatalogueDao();

    @Override
    protected CatalogueDao dao() {
        return dao;
    }
}
