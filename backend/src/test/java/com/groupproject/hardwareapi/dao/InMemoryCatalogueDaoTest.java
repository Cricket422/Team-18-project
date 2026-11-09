package com.groupproject.hardwareapi.dao;

/** Runs the shared DAO checks against the in-memory implementation. No database needed. */
class InMemoryCatalogueDaoTest extends CatalogueDaoContractTest {

    private final CatalogueDao dao = new InMemoryCatalogueDao();

    @Override
    protected CatalogueDao dao() {
        return dao;
    }
}
