package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.BeforeEach;

/** Runs the shared wishlist checks against {@link InMemoryWishlistDao}. */
@UnitTest
class InMemoryWishlistDaoTest extends WishlistDaoContractTest {

    private WishlistDao dao;
    private long nextUser = 1;

    @BeforeEach
    void setUp() {
        dao = new InMemoryWishlistDao();
    }

    @Override
    protected WishlistDao dao() {
        return dao;
    }

    @Override
    protected long newUser() {
        return nextUser++;
    }
}
