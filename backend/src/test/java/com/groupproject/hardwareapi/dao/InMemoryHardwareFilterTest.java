package com.groupproject.hardwareapi.dao;

/** Runs the hardware filter checks against the in-memory DAO. */
class InMemoryHardwareFilterTest extends HardwareFilterContractTest {

    private final CatalogueDao dao = new InMemoryCatalogueDao();

    @Override
    protected CatalogueDao dao() {
        return dao;
    }
}
