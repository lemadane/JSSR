package com.jssr.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a public record as a JSSR component without implementing the core interface.
 * The record must declare a public, non-static, no-argument String render() method
 * with no checked exceptions. Enable the JSSR annotation processor for compile-time validation.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface JssrComponent {}
