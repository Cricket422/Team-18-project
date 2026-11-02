package com.groupproject.hardwareapi.dao;

import com.groupproject.hardwareapi.model.AuditRow;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks every {@link AuditDao} method, against both the in-memory and the SQL version. */
abstract class AuditDaoContractTest {

    protected abstract AuditDao dao();

    /** A new admin account; returns its user ID. */
    protected abstract long newAdmin();

    /** A new ordinary account; returns its user ID. */
    protected abstract long newUser();

    @Test
    void record_storesEveryField() {
        long admin = newAdmin();
        long sam = newUser();
        AuditRow row = dao().record(admin, "role_change", sam, "role user -> admin");
        assertThat(row.auditId()).isPositive();
        assertThat(row.adminId()).isEqualTo(admin);
        assertThat(row.action()).isEqualTo("role_change");
        assertThat(row.targetUserId()).isEqualTo(sam);
        assertThat(row.details()).isEqualTo("role user -> admin");
        assertThat(row.createdAt()).isNotNull();
    }

    @Test
    void find_newestFirst_filteredByTargetAndAdmin_withPaging() {
        long admin1 = newAdmin();
        long admin2 = newAdmin();
        long sam = newUser();
        long priya = newUser();
        AuditRow first = dao().record(admin1, "suspend", sam, null);
        AuditRow second = dao().record(admin2, "password_reset", priya, "temporary password set");
        AuditRow third = dao().record(admin1, "reactivate", sam, null);

        assertThat(dao().find(null, null, 50, 0)).containsExactly(third, second, first);
        assertThat(dao().find(sam, null, 50, 0)).containsExactly(third, first);
        assertThat(dao().find(null, admin2, 50, 0)).containsExactly(second);
        assertThat(dao().find(sam, admin2, 50, 0)).isEmpty();
        assertThat(dao().find(null, null, 1, 1)).containsExactly(second);
        assertThat(dao().count(null, null)).isEqualTo(3);
        assertThat(dao().count(sam, null)).isEqualTo(2);
        assertThat(dao().count(null, admin2)).isEqualTo(1);
    }
}
