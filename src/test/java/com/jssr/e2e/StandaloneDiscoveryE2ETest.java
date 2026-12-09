package com.jssr.e2e;

import com.jssr.core.JssrComponent;
import com.jssr.standalone.fixture.StandaloneApp;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.*;

class StandaloneDiscoveryE2ETest {
    @TempDir Path temporary;

    @ParameterizedTest
    @CsvSource({"false,false", "false,true", "true,false", "true,true"})
    void discoversAndRendersOverHttpWithoutSpring(boolean packaged, boolean compiled) throws Exception {
        Path classes = temporary.resolve("classes with spaces");
        Files.createDirectories(classes);
        copyPackage(JssrComponent.class, "com/jssr/core", classes);
        copyPackage(com.jssr.annotation.JssrComponent.class, "com/jssr/annotation", classes);
        copyPackage(StandaloneApp.class, "com/jssr/standalone/fixture", classes);
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> command;
        if (packaged) {
            Path jar = temporary.resolve("standalone app.jar");
            var manifest = new Manifest();
            manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
            manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, StandaloneApp.class.getName());
            try (var output = new JarOutputStream(Files.newOutputStream(jar), manifest);
                 var files = Files.walk(classes)) {
                // Deliberately omit directory entries: ClassLoader.getResources(package) will find nothing.
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    output.putNextEntry(new JarEntry(classes.relativize(file).toString().replace(File.separatorChar, '/')));
                    Files.copy(file, output);
                    output.closeEntry();
                }
            }
            command = List.of(java, "-jar", jar.toString(), Boolean.toString(compiled));
        } else {
            command = List.of(java, "-cp", classes.toString(), StandaloneApp.class.getName(), Boolean.toString(compiled));
        }
        Path log = temporary.resolve("server.log");
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            int port = awaitPort(process, log);
            tryRequest(port, "Alice%20%26%20Bob", "<main><h1>Hello, Alice &amp; Bob!</h1></main>");
            tryRequest(port, "Dana", "<main><h1>Hello, Dana!</h1></main>");
        } finally {
            process.destroyForcibly();
            assertTrue(process.waitFor(10, TimeUnit.SECONDS), "Standalone server did not stop");
        }
    }

    private static void copyPackage(Class<?> marker, String packagePath, Path target) throws Exception {
        Path root = Path.of(marker.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (var files = Files.walk(root.resolve(packagePath))) {
            for (Path source : files.filter(Files::isRegularFile).toList()) {
                Path destination = target.resolve(root.relativize(source));
                Files.createDirectories(destination.getParent());
                Files.copy(source, destination);
            }
        }
    }

    private static int awaitPort(Process process, Path log) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (System.nanoTime() < deadline && process.isAlive()) {
            for (String line : Files.readAllLines(log)) {
                if (line.startsWith("PORT=")) return Integer.parseInt(line.substring(5));
            }
            Thread.sleep(50);
        }
        fail("Standalone server failed to start: " + Files.readString(log));
        return -1;
    }

    private static void tryRequest(int port, String name, String expected) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/" + name))
                .timeout(Duration.ofSeconds(20)).build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        assertEquals(expected, response.body());
    }
}
