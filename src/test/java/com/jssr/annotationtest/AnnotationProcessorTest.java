package com.jssr.annotationtest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnnotationProcessorTest {
    @TempDir Path temporary;

    private boolean compile(String declaration) throws Exception {
        Path source = temporary.resolve("Example.java");
        Files.writeString(source, "@com.jssr.annotation.JssrComponent " + declaration);
        Path jar = Path.of(System.getProperty("jssr.library.jar"));
        assertTrue(Files.exists(jar), "Integration test build must package the library first");
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var manager = compiler.getStandardFileManager(diagnostics, null, null)) {
            boolean result = compiler.getTask(null, manager, diagnostics,
                    List.of("--release", "17", "-classpath", jar.toString(), "-processorpath", jar.toString(),
                            "-d", temporary.toString()), null,
                    manager.getJavaFileObjects(source.toFile())).call();
            if (!result) assertTrue(diagnostics.getDiagnostics().stream()
                    .anyMatch(d -> d.getMessage(null).contains("@JssrComponent")), diagnostics.getDiagnostics().toString());
            return result;
        }
    }

    @Test
    void packagedProcessorAcceptsValidAnnotatedRecord() throws Exception {
        assertTrue(compile("public record Example(String name) { public String render() { return \"<b>${name}</b>\"; } }"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "public record Example() {}",
            "public record Example() { public int render() { return 1; } }",
            "public record Example() { public static String render() { return \"\"; } }",
            "public record Example() { private String render() { return \"\"; } }",
            "public record Example() { public String render(String name) { return name; } }",
            "public record Example() { public String render() throws Exception { return \"\"; } }",
            "record Example() { public String render() { return \"\"; } }",
            "public class Example { public String render() { return \"\"; } }"
    })
    void packagedProcessorRejectsInvalidContracts(String declaration) throws Exception {
        assertFalse(compile(declaration));
    }
}
