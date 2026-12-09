package com.jssr.core;

/** Entry points for either component style, without an annotation/interface import collision. */
public final class Jssr {
    private Jssr() {}
    public static String render(Object component) { return JssrComponent.render(component); }
    public static String renderPrecompiled(Object component) {
        return JssrComponent.renderPrecompiled(component, java.util.Collections.emptyMap());
    }
    public static void registerPackage(Class<?> marker) { JssrComponent.registerPackage(marker); }
    public static void registerPackage(String basePackage) { JssrComponent.registerPackage(basePackage); }
    public static void registerPackages(ClassLoader loader, String... packages) {
        JssrComponent.registerPackages(loader, packages);
    }
    public static void unregister(String tag) { ComponentTypes.unregister(tag); }
    public static Class<?> registeredComponent(String tag) { return ComponentTypes.registered(tag); }
    public static void register(String tag, Class<?> component) { JssrComponent.register(tag, component); }
}
