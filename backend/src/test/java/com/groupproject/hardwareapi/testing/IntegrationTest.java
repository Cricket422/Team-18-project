package com.groupproject.hardwareapi.testing;

import org.junit.jupiter.api.Tag;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * An integration test: checks parts working together, through the Spring application (HTTP requests through the
 * controllers, services and DAOs, with MockMvc) or against a real PostgreSQL started in Docker (Testcontainers).
 * Run only these with {@code mvn test -Dgroups=integration}; the PostgreSQL ones are skipped without Docker.
 * See TESTING.md at the top of the repository for how the tests are organised.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@Tag("integration")
public @interface IntegrationTest {
}
