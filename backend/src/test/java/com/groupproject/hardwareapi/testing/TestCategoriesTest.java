package com.groupproject.hardwareapi.testing;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.commons.support.HierarchyTraversalMode;
import org.junit.platform.commons.support.ReflectionSupport;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every test class must say what kind of test it is, with {@link UnitTest} or {@link IntegrationTest}, because CI runs
 * the two kinds separately: a test with neither would never run there. This fails, naming the class, if one is missing.
 */
@UnitTest
class TestCategoriesTest {

    private static final Set<String> KINDS = Set.of("unit", "integration");

    @Test
    void everyTestClass_isAUnitOrIntegrationTest() {
        List<Class<?>> testClasses = ReflectionSupport.findAllClassesInPackage("com.groupproject.hardwareapi",
                c -> !Modifier.isAbstract(c.getModifiers()) && !c.isAnnotation() && hasTests(c), name -> true);
        assertThat(testClasses).as("test classes found").hasSizeGreaterThan(40);

        List<String> missing = testClasses.stream().filter(c -> tags(c).stream().noneMatch(KINDS::contains))
                .map(Class::getName).sorted().toList();
        assertThat(missing).as("test classes without @UnitTest or @IntegrationTest").isEmpty();

        List<String> both = testClasses.stream().filter(c -> tags(c).containsAll(KINDS))
                .map(Class::getName).sorted().toList();
        assertThat(both).as("test classes marked as both unit and integration").isEmpty();
    }

    private static boolean hasTests(Class<?> c) {
        return !AnnotationSupport.findAnnotatedMethods(c, Test.class, HierarchyTraversalMode.TOP_DOWN).isEmpty()
                || !AnnotationSupport.findAnnotatedMethods(c, TestFactory.class, HierarchyTraversalMode.TOP_DOWN).isEmpty();
    }

    /** The class's tags, including those from its superclasses and from annotations such as {@link UnitTest}. */
    private static Set<String> tags(Class<?> c) {
        return AnnotationSupport.findRepeatableAnnotations(c, Tag.class).stream().map(Tag::value)
                .collect(Collectors.toSet());
    }
}
