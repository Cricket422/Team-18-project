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

    /** Erases the account (PostgreSQL only lets the log be blanked for an erased account). */
    protected abstract void eraseUser(long userId);

    @Test
    void record_storesEveryField() {
        long admin = newAdmin();
        long sam = newUser();
        AuditRow row = dao().record(admin, "role_change", sam, null, "role user -> admin");
        assertThat(row.auditId()).isPositive();
        assertThat(row.adminId()).isEqualTo(admin);
        assertThat(row.action()).isEqualTo("role_change");
        assertThat(row.targetUserId()).isEqualTo(sam);
        assertThat(row.submissionId()).isNull();
        assertThat(row.details()).isEqualTo("role user -> admin");
        assertThat(row.createdAt()).isNotNull();

        AuditRow hardware = dao().record(admin, "hardware_approve", null, 42L, "'Latitude 7490'");
        assertThat(hardware.targetUserId()).isNull();
        assertThat(hardware.submissionId()).isEqualTo(42L);
    }

    @Test
    void find_newestFirst_filteredByTargetSubmissionAndAdmin_withPaging() {
        long admin1 = newAdmin();
        long admin2 = newAdmin();
        long sam = newUser();
        long priya = newUser();
        AuditRow first = dao().record(admin1, "suspend", sam, null, null);
        AuditRow second = dao().record(admin2, "password_reset", priya, null, "temporary password set");
        AuditRow third = dao().record(admin1, "reactivate", sam, null, null);
        AuditRow fourth = dao().record(admin2, "hardware_create", null, 7L, "'New laptop'");

        assertThat(dao().find(null, null, null, 50, 0)).containsExactly(fourth, third, second, first);
        assertThat(dao().find(sam, null, null, 50, 0)).containsExactly(third, first);
        assertThat(dao().find(null, 7L, null, 50, 0)).containsExactly(fourth);
        assertThat(dao().find(null, null, admin2, 50, 0)).containsExactly(fourth, second);
        assertThat(dao().find(sam, null, admin2, 50, 0)).isEmpty();
        assertThat(dao().find(null, null, null, 1, 1)).containsExactly(third);
        assertThat(dao().count(null, null, null)).isEqualTo(4);
        assertThat(dao().count(sam, null, null)).isEqualTo(2);
        assertThat(dao().count(null, 7L, null)).isEqualTo(1);
        assertThat(dao().count(null, null, admin2)).isEqualTo(2);
    }

    @Test
    void eraseDetails_blanksOnlyEditsAndSuspensionReasons_aboutThatAccount() {
        long admin = newAdmin();
        long sam = newUser();
        long priya = newUser();
        AuditRow edit = dao().record(admin, "account_edit", sam, null, "email sam@example.com -> sam.s@example.com");
        AuditRow suspend = dao().record(admin, "suspend", sam, null, "reason: Sam asked us to");
        AuditRow plainSuspend = dao().record(admin, "suspend", sam, null, null);
        AuditRow role = dao().record(admin, "role_change", sam, null, "role user -> admin");
        AuditRow priyaEdit = dao().record(admin, "account_edit", priya, null, "name 'Priya' -> 'Priya K'");
        eraseUser(sam);

        assertThat(dao().eraseDetails(sam)).isEqualTo(2);

        assertThat(dao().find(sam, null, null, 50, 0))
                .extracting(AuditRow::auditId, AuditRow::details)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(edit.auditId(), AuditDao.ERASED_DETAILS),
                        org.assertj.core.groups.Tuple.tuple(suspend.auditId(), AuditDao.ERASED_DETAILS),
                        org.assertj.core.groups.Tuple.tuple(plainSuspend.auditId(), null),
                        org.assertj.core.groups.Tuple.tuple(role.auditId(), "role user -> admin"));
        assertThat(dao().find(priya, null, null, 50, 0)).containsExactly(priyaEdit);   // someone else: untouched
        assertThat(dao().eraseDetails(sam)).isZero();                                    // already done
    }
}
