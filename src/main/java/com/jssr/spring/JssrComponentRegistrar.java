package com.jssr.spring;

import com.jssr.core.JssrComponent;
import com.jssr.core.ComponentTypes;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Startup discovery for {@link EnableJssr}; never called from the render path. */
public final class JssrComponentRegistrar implements ImportBeanDefinitionRegistrar {
    private final Environment environment;
    private final ResourceLoader resourceLoader;

    public JssrComponentRegistrar(Environment environment, ResourceLoader resourceLoader) {
        this.environment = environment;
        this.resourceLoader = resourceLoader;
    }

    @Override
    public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
        Map<String, Object> attributes = metadata.getAnnotationAttributes(EnableJssr.class.getName());
        if (attributes == null) return;

        Set<String> packages = new LinkedHashSet<>();
        for (String name : (String[]) attributes.get("basePackages")) {
            packages.add(environment.resolveRequiredPlaceholders(name).trim());
        }
        for (Class<?> marker : (Class<?>[]) attributes.get("basePackageClasses")) {
            packages.add(marker.getPackageName());
        }
        if (packages.isEmpty()) packages.add(ClassUtils.getPackageName(metadata.getClassName()));
        if (packages.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("@EnableJssr requires a named package; scanning the entire classpath is not supported");
        }

        var scanner = new ClassPathScanningCandidateComponentProvider(false, environment);
        scanner.setResourceLoader(resourceLoader);
        scanner.addIncludeFilter(new AssignableTypeFilter(JssrComponent.class));
        scanner.addIncludeFilter(new AnnotationTypeFilter(com.jssr.annotation.JssrComponent.class));
        Map<String, Class<?>> discovered = new LinkedHashMap<>();
        for (String basePackage : packages) {
            for (var candidate : scanner.findCandidateComponents(basePackage)) {
                Class<?> type;
                try {
                    // Discovery must not execute component static initializers or constructors.
                    type = Class.forName(candidate.getBeanClassName(), false, resourceLoader.getClassLoader());
                } catch (ClassNotFoundException e) {
                    throw new IllegalStateException("Cannot load JSSR component " + candidate.getBeanClassName(), e);
                }
                if (type.isAnnotationPresent(com.jssr.annotation.JssrComponent.class)) ComponentTypes.validate(type);
                if (!type.isRecord() || !Modifier.isPublic(type.getModifiers())) continue;
                ComponentTypes.validate(type);
                Class<?> component = type;
                Class<?> previous = discovered.putIfAbsent(type.getSimpleName(), component);
                checkConflict(type.getSimpleName(), previous, component);
            }
        }

        ComponentTypes.registerDiscovered(discovered);
    }

    private static void checkConflict(String name, Class<?> previous, Class<?> type) {
        if (previous != null && previous != type) {
            throw new IllegalStateException("Duplicate JSSR tag '" + name + "': " + previous.getName()
                    + " and " + type.getName() + ". Use distinct record names or narrower @EnableJssr packages.");
        }
    }
}
