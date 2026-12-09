package com.jssr.spring;

import com.jssr.autoreg.AutoRegistrationE2ETest.AutoGreeting;
import com.jssr.core.JssrComponent;
import com.jssr.registrationconflicts.DuplicateComponents;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.type.AnnotationMetadata;

import static org.junit.jupiter.api.Assertions.*;

class JssrComponentRegistrarTest {
    private void scan(Class<?> config) {
        new JssrComponentRegistrar(new StandardEnvironment(), new DefaultResourceLoader())
                .registerBeanDefinitions(AnnotationMetadata.introspect(config), new DefaultListableBeanFactory());
    }

    @EnableJssr(basePackages = "com.jssr.autoreg", basePackageClasses = AutoGreeting.class)
    static class Packages {}

    @EnableJssr(basePackageClasses = DuplicateComponents.class)
    static class Duplicates {}

    @EnableJssr(basePackages = " ")
    static class EmptyPackage {}

    @Test
    void repeatedAndOverlappingPackagesAreIdempotent() {
        scan(Packages.class);
        scan(Packages.class);
        assertSame(AutoGreeting.class, com.jssr.core.Jssr.registeredComponent("AutoGreeting"));
    }

    @Test
    void duplicateNamesFailWithoutPartiallyRegistering() {
        var before = new java.util.HashMap<>(JssrComponent.REGISTRY);
        var error = assertThrows(IllegalStateException.class, () -> scan(Duplicates.class));
        assertTrue(error.getMessage().contains("Duplicate JSSR tag 'ConflictingTag'"));
        assertEquals(before, JssrComponent.REGISTRY);
    }

    @Test
    void explicitConflictingRegistrationIsNotOverwritten() {
        var previous = JssrComponent.REGISTRY.put("AutoGreeting", DuplicateComponents.First.ConflictingTag.class);
        try {
            assertThrows(IllegalStateException.class, () -> scan(Packages.class));
            assertSame(DuplicateComponents.First.ConflictingTag.class, com.jssr.core.Jssr.registeredComponent("AutoGreeting"));
        } finally {
            if (previous == null) JssrComponent.REGISTRY.remove("AutoGreeting");
            else JssrComponent.REGISTRY.put("AutoGreeting", previous);
        }
    }

    @Test
    void rejectsWholeClasspathScan() {
        assertThrows(IllegalArgumentException.class, () -> scan(EmptyPackage.class));
    }
}
