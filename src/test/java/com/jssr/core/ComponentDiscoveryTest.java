package com.jssr.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.ToolProvider;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.*;

class ComponentDiscoveryTest {
    @TempDir Path temporary;

    @Test
    void duplicateNamesFailBeforeChangingRegistry() {
        var before = new HashMap<>(JssrComponent.REGISTRY);
        var error = assertThrows(IllegalStateException.class,
                () -> JssrComponent.registerPackage("com.jssr.registrationconflicts"));
        assertTrue(error.getMessage().contains("Duplicate JSSR tag 'ConflictingTag'"));
        assertEquals(before, JssrComponent.REGISTRY);
    }

    @Test
    void rejectsUnboundedOrMalformedPackages() {
        for (String name : new String[]{"", " ", "com/example", "com.example.*", ".", "com..example"}) {
            assertThrows(IllegalArgumentException.class, () -> JssrComponent.registerPackage(name));
        }
        assertThrows(IllegalArgumentException.class,
                () -> JssrComponent.registerPackages(getClass().getClassLoader()));
    }

    @Test
    void discoversJarWithoutDirectoryEntriesThroughManifestAndCustomLoader() throws Exception {
        Path source = temporary.resolve("ManifestGreeting.java");
        Files.writeString(source, """
                package external.parts;
                import com.jssr.core.JssrComponent;
                public record ManifestGreeting(String name) implements JssrComponent {
                    public String render() { return "<b>${name}</b>"; }
                }
                """);
        Path classes = Files.createDirectory(temporary.resolve("compiled"));
        String corePath = Path.of(JssrComponent.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "--release", "17", "-cp", corePath, "-d", classes.toString(), source.toString()));
        Path dependency = temporary.resolve("components with spaces.jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(dependency))) {
            jar.putNextEntry(new JarEntry("external/parts/ManifestGreeting.class"));
            Files.copy(classes.resolve("external/parts/ManifestGreeting.class"), jar);
            jar.closeEntry();
        }
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.CLASS_PATH, "components%20with%20spaces.jar");
        Path application = temporary.resolve("application.jar");
        try (var ignored = new JarOutputStream(Files.newOutputStream(application), manifest)) { }
        var previous = JssrComponent.REGISTRY.get("ManifestGreeting");
        try (var loader = new URLClassLoader(new URL[]{application.toUri().toURL()}, getClass().getClassLoader())) {
            assertFalse(loader.getResources("external/parts").hasMoreElements());
            JssrComponent.registerPackages(loader, "external.parts", "external");
            JssrComponent.registerPackages(loader, "external.parts");
            Class<?> type = JssrComponent.REGISTRY.get("ManifestGreeting");
            assertNotNull(type);
            assertSame(loader, type.getClassLoader());
            var component = (JssrComponent) type.getConstructor(String.class).newInstance("Alice & Bob");
            assertEquals("<b>Alice &amp; Bob</b>", JssrComponent.render(component));

            JssrComponent.REGISTRY.put("ManifestGreeting", OtherComponent.class);
            assertThrows(IllegalStateException.class, () -> JssrComponent.registerPackages(loader, "external.parts"));
            assertSame(OtherComponent.class, JssrComponent.REGISTRY.get("ManifestGreeting"));
        } finally {
            if (previous == null) JssrComponent.REGISTRY.remove("ManifestGreeting");
            else JssrComponent.REGISTRY.put("ManifestGreeting", previous);
        }
        // The scanner must not leave JAR handles open after discovery.
        Files.delete(application);
        Files.delete(dependency);
    }

    public record OtherComponent() implements JssrComponent {
        public String render() { return "other"; }
    }
}
