package com.jssr.core;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/** Shared component contracts for the interface and annotation styles. */
public final class ComponentTypes {
    private ComponentTypes() {}

    // Keep the existing, strongly typed interface registry compatible with existing callers.
    private static final Map<String, Class<?>> ANNOTATED = new ConcurrentHashMap<>();
    private static final ClassValue<Boolean> ANNOTATED_TYPES = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            return type.isAnnotationPresent(com.jssr.annotation.JssrComponent.class);
        }
    };
    private static final ClassValue<Method> RENDER_METHODS = new ClassValue<>() {
        @Override protected Method computeValue(Class<?> type) {
            if (!ANNOTATED_TYPES.get(type) || !type.isRecord()) {
                throw new IllegalArgumentException(type.getName() + " must implement JssrComponent or be an @JssrComponent record");
            }
            for (Class<?> enclosing = type; enclosing != null; enclosing = enclosing.getEnclosingClass()) {
                if (!Modifier.isPublic(enclosing.getModifiers())) {
                    throw new IllegalArgumentException("Annotated JSSR records and enclosing types must be public: " + type.getName());
                }
            }
            try {
                Method method = type.getDeclaredMethod("render");
                if (method.getReturnType() != String.class || !Modifier.isPublic(method.getModifiers())
                        || Modifier.isStatic(method.getModifiers())) {
                    throw new NoSuchMethodException("Expected public String render()");
                }
                for (Class<?> exception : method.getExceptionTypes()) {
                    if (!RuntimeException.class.isAssignableFrom(exception) && !Error.class.isAssignableFrom(exception)) {
                        throw new NoSuchMethodException("render() cannot declare checked exceptions");
                    }
                }
                return method;
            } catch (NoSuchMethodException e) {
                throw new IllegalArgumentException("Annotated JSSR record " + type.getName()
                        + " must declare public String render() with no arguments or checked exceptions", e);
            }
        }
    };

    public static boolean isComponentClass(Class<?> type) {
        return JssrComponent.class.isAssignableFrom(type)
                || ANNOTATED_TYPES.get(type);
    }

    public static boolean isComponent(Object value) {
        return value != null && isComponentClass(value.getClass());
    }

    public static void validate(Class<?> type) {
        Objects.requireNonNull(type, "componentClass");
        if (ANNOTATED_TYPES.get(type)
                || !JssrComponent.class.isAssignableFrom(type)) RENDER_METHODS.get(type);
    }

    public static String template(Object component) {
        validate(component.getClass());
        if (component instanceof JssrComponent legacy) return legacy.render();
        try {
            return (String) RENDER_METHODS.get(component.getClass()).invoke(component);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException cause) throw cause;
            if (e.getCause() instanceof Error cause) throw cause;
            throw new IllegalStateException("Component render() failed", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot invoke component render()", e);
        }
    }

    public static Class<?> registered(String tagName) {
        Class<?> legacy = JssrComponent.REGISTRY.get(tagName);
        return legacy != null ? legacy : ANNOTATED.get(tagName);
    }

    static void unregister(String tagName) {
        synchronized (JssrComponent.REGISTRY) {
            JssrComponent.REGISTRY.remove(tagName);
            ANNOTATED.remove(tagName);
        }
    }

    static boolean registryEmpty() { return JssrComponent.REGISTRY.isEmpty() && ANNOTATED.isEmpty(); }

    static void register(String tagName, Class<?> type) {
        Objects.requireNonNull(tagName, "tagName");
        validate(type);
        synchronized (JssrComponent.REGISTRY) {
            if (JssrComponent.class.isAssignableFrom(type)) {
                JssrComponent.REGISTRY.put(tagName, type.asSubclass(JssrComponent.class));
                ANNOTATED.remove(tagName);
            } else {
                ANNOTATED.put(tagName, type);
                JssrComponent.REGISTRY.remove(tagName);
            }
        }
    }

    /** Validate an entire discovery batch before registering either component style. */
    public static void registerDiscovered(Map<String, Class<?>> discovered) {
        discovered.values().forEach(ComponentTypes::validate);
        synchronized (JssrComponent.REGISTRY) {
            discovered.forEach((name, type) -> {
                Class<?> previous = registered(name);
                if (previous != null && previous != type) {
                    throw new IllegalStateException("Duplicate JSSR tag '" + name + "': " + previous.getName()
                            + " and " + type.getName() + ". Use distinct record names or narrower packages.");
                }
            });
            discovered.forEach(ComponentTypes::register);
        }
    }
}
