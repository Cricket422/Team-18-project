package com.groupproject.hardwareapi.testing;

import org.junit.jupiter.api.Tag;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A unit test: checks one class or rule on its own, with no Spring application context, database or Docker.
 * Fast, and runs anywhere. Run only these with {@code mvn test -Dgroups=unit}.
 * See TESTING.md at the top of the repository for how the tests are organised.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@Tag("unit")
public @interface UnitTest {
}
