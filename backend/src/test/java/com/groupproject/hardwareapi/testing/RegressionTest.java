package com.groupproject.hardwareapi.testing;

import org.junit.jupiter.api.Tag;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A regression test: pins down an answer that must not change by accident, such as a bug that was fixed or results
 * agreed with the data pipeline. Goes on a class or a single test, alongside {@link UnitTest} or
 * {@link IntegrationTest}. When you fix a bug, add a test that would have caught it and mark it with this, saying
 * what the bug was. Run only these with {@code mvn test -Dgroups=regression}.
 * See TESTING.md at the top of the repository for how the tests are organised.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@Tag("regression")
public @interface RegressionTest {
}
