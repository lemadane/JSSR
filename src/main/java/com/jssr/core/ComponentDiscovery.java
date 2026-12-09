package com.jssr.core;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.jar.Attributes;

/** JDK-only startup discovery for ordinary classpath directories and JAR files. */
final class ComponentDiscovery {
    private ComponentDiscovery() {}

    static void register(ClassLoader loader, String... basePackages) {
        Objects.requireNonNull(loader, "classLoader");
        Objects.requireNonNull(basePackages, "basePackages");
        if (basePackages.length == 0) throw new IllegalArgumentException("Specify at least one package");
        Set<String> packages = new LinkedHashSet<>();
        for (String name : basePackages) {
            if (name == null || !javax.lang.model.SourceVersion.isName(name)) {
                throw new IllegalArgumentException("Expected a named Java package, got: " + name);
            }
            packages.add(name);
        }
        Set<String> names = new TreeSet<>();
        try {
            Set<Path> roots = classpathRoots(loader);
            for (String name : packages) {
                String prefix = name.replace('.', '/') + "/";
                // Resource lookup also supports class loaders that hide their classpath roots.
                var resources = loader.getResources(prefix.substring(0, prefix.length() - 1));
                while (resources.hasMoreElements()) {
                    URL url = resources.nextElement();
                    if (url.getProtocol().equals("file")) {
                        scanDirectory(Path.of(url.toURI()), name, names);
                    } else if (url.getProtocol().equals("jar")) {
                        var connection = (JarURLConnection) url.openConnection();
                        connection.setUseCaches(false);
                        try (JarFile jar = connection.getJarFile()) {
                            scanJar(jar, prefix, names);
                        }
                    } else {
                        throw new IllegalStateException("Unsupported component package URL: " + url
                                + ". Use the container's discovery integration for custom class loaders.");
                    }
                }
                // JARs need not contain directory entries, so resources alone are insufficient.
                for (Path root : roots) {
                    if (Files.isDirectory(root)) {
                        scanDirectory(root.resolve(prefix), name, names);
                    } else if (Files.isRegularFile(root) && root.toString().endsWith(".jar")) {
                        try (JarFile jar = new JarFile(root.toFile(), true, JarFile.OPEN_READ, Runtime.version())) {
                            scanJar(jar, prefix, names);
                        }
                    }
                }
            }
        } catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("Cannot discover JSSR components in " + packages, e);
        }

        Map<String, Class<?>> found = new LinkedHashMap<>();
        for (String name : names) {
            Class<?> type;
            try {
                type = Class.forName(name, false, loader);
                if (type.isAnnotationPresent(com.jssr.annotation.JssrComponent.class)) ComponentTypes.validate(type);
                if (!type.isRecord() || !ComponentTypes.isComponentClass(type) || !isPublic(type)) continue;
            } catch (ClassNotFoundException | LinkageError e) {
                throw new IllegalStateException("Cannot inspect " + name + "; check its runtime dependencies", e);
            }
            ComponentTypes.validate(type);
            var component = type;
            checkConflict(type.getSimpleName(), found.putIfAbsent(type.getSimpleName(), component), type);
        }
        ComponentTypes.registerDiscovered(found);
    }

    private static Set<Path> classpathRoots(ClassLoader loader) throws URISyntaxException {
        Set<Path> roots = new LinkedHashSet<>();
        for (ClassLoader current = loader; current != null; current = current.getParent()) {
            if (current instanceof URLClassLoader urls) {
                for (URL url : urls.getURLs()) {
                    if (url.getProtocol().equals("file")) roots.add(Path.of(url.toURI()));
                }
            }
            if (current == ClassLoader.getSystemClassLoader()) {
                for (String entry : System.getProperty("java.class.path", "").split(File.pathSeparator)) {
                    roots.add(Path.of(entry.isEmpty() ? "." : entry));
                }
            }
        }
        // java.class.path lists the executable JAR, but not its manifest Class-Path entries.
        var pending = new ArrayDeque<>(roots);
        while (!pending.isEmpty()) {
            Path root = pending.removeFirst();
            if (!Files.isRegularFile(root) || !root.toString().endsWith(".jar")) continue;
            try (var jar = new JarFile(root.toFile())) {
                var manifest = jar.getManifest();
                if (manifest == null) continue;
                String entries = manifest.getMainAttributes().getValue(Attributes.Name.CLASS_PATH);
                if (entries == null || entries.isBlank()) continue;
                for (String entry : entries.trim().split("\\s+")) {
                    var uri = root.toAbsolutePath().toUri().resolve(entry);
                    if ("file".equals(uri.getScheme())) {
                        Path dependency = Path.of(uri).toAbsolutePath().normalize();
                        if (roots.add(dependency)) pending.addLast(dependency);
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read classpath JAR " + root, e);
            }
        }
        return roots;
    }

    private static void scanDirectory(Path directory, String basePackage, Set<String> names) throws IOException {
        if (!Files.isDirectory(directory)) return;
        try (var files = Files.walk(directory)) {
            files.filter(Files::isRegularFile).forEach(file -> {
                String relative = directory.relativize(file).toString().replace(File.separatorChar, '.');
                if (relative.endsWith(".class")) addName(basePackage + "." + relative, names);
            });
        }
    }

    private static void scanJar(JarFile jar, String prefix, Set<String> names) {
        try (var entries = jar.versionedStream()) {
            entries.filter(entry -> !entry.isDirectory() && entry.getName().startsWith(prefix)
                    && entry.getName().endsWith(".class"))
                    .forEach(entry -> addName(entry.getName().replace('/', '.'), names));
        }
    }

    private static void addName(String classFile, Set<String> names) {
        String name = classFile.substring(0, classFile.length() - ".class".length());
        if (!name.endsWith("package-info") && !name.endsWith("module-info")) names.add(name);
    }

    private static boolean isPublic(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
            if (!Modifier.isPublic(current.getModifiers())) return false;
        }
        return true;
    }

    private static void checkConflict(String name, Class<?> previous, Class<?> type) {
        if (previous != null && previous != type) {
            throw new IllegalStateException("Duplicate JSSR tag '" + name + "': " + previous.getName()
                    + " and " + type.getName() + ". Use distinct record names or narrower packages.");
        }
    }
}
