package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;

/** Runs the hardware filter checks against the in-memory DAO. */
@UnitTest
class InMemoryHardwareFilterTest extends HardwareFilterContractTest {

    private final CatalogueDao dao = new InMemoryCatalogueDao();

    @Override
    protected CatalogueDao dao() {
        return dao;
    }
}
