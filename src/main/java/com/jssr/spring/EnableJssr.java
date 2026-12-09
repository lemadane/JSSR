package com.jssr.spring;

import org.springframework.context.annotation.Import;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enables MVC rendering and discovers public component records once at startup.
 * Tags use record simple names. Components are not instantiated as Spring beans.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import({JssrMvcConfig.class, JssrComponentRegistrar.class})
public @interface EnableJssr {
    /** Packages to scan recursively; defaults to the annotated class's package. */
    String[] basePackages() default {};

    /** Type-safe package markers, combined with {@link #basePackages()}. */
    Class<?>[] basePackageClasses() default {};
}
