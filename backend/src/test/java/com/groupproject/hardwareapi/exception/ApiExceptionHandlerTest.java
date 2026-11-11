package com.groupproject.hardwareapi.exception;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The error answers that are hard to cause through the app on purpose: the database going down, a bug, or a
 * permission check inside a service. What matters is the status, and that nothing internal (the exception's own
 * message, which can name tables, SQL or file paths) is sent to the browser.
 */
@UnitTest
class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void theDatabaseBeingDown_is503_withoutTheDriversMessage() {
        ProblemDetail p = handler.databaseUnavailable(
                new DataAccessResourceFailureException("Connection to db:5432 refused. password authentication failed"));
        assertThat(p.getStatus()).isEqualTo(503);
        assertThat(p.getDetail()).isEqualTo("The catalogue database is unavailable");
    }

    @Test
    void anUnexpectedError_is500_withoutItsDetails() {
        ProblemDetail p = handler.unexpected(new IllegalStateException("NullPointer in SqlUserDao at line 42"));
        assertThat(p.getStatus()).isEqualTo(500);
        assertThat(p.getDetail()).isEqualTo("Something went wrong on the server").doesNotContain("SqlUserDao");
    }

    @Test
    void aPermissionCheckInsideTheApp_is403() {
        ProblemDetail p = handler.forbidden(new AccessDeniedException("Not an admin"));
        assertThat(p.getStatus()).isEqualTo(403);
        assertThat(p.getDetail()).isEqualTo("You don't have permission to do that");
    }
}
