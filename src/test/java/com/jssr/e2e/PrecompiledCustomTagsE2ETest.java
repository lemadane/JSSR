package com.jssr.e2e;

import com.jssr.core.JssrComponent;
import com.jssr.core.RawHtml;
import com.jssr.core.compiler.CompilationFailureMode;
import com.jssr.core.compiler.CompilationStatus;
import com.jssr.core.compiler.JssrPrecompiler;
import com.jssr.spring.JssrMvcConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = PrecompiledCustomTagsE2ETest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class PrecompiledCustomTagsE2ETest {
    @LocalServerPort
    private int port;

    private boolean previousPrecompilation;
    private CompilationFailureMode previousFailureMode;
    private final Map<String, Class<? extends JssrComponent>> previousTags = new java.util.HashMap<>();
    private static final Map<String, Class<? extends JssrComponent>> TAGS = Map.of(
            "E2eLabel", Label.class, "E2ePanel", Panel.class, "E2eNames", Names.class);

    @BeforeEach
    void enablePrecompilation() {
        previousPrecompilation = JssrPrecompiler.isGlobalPrecompilationEnabled();
        previousFailureMode = JssrPrecompiler.getFailureMode();
        JssrPrecompiler.clearCache();
        JssrPrecompiler.setFailureMode(CompilationFailureMode.FAIL_FAST);
        JssrPrecompiler.enableGlobalPrecompilation(true);
        TAGS.forEach((name, type) -> previousTags.put(name, JssrComponent.REGISTRY.put(name, type)));
    }

    @AfterEach
    void restoreRenderer() {
        previousTags.forEach((name, type) -> {
            if (type == null) JssrComponent.REGISTRY.remove(name);
            else JssrComponent.register(name, type);
        });
        JssrPrecompiler.enableGlobalPrecompilation(previousPrecompilation);
        JssrPrecompiler.setFailureMode(previousFailureMode);
        JssrPrecompiler.clearCache();
    }

    @Test
    void rendersRegisteredSelfClosingTagThroughHttpConverter() throws Exception {
        // Registration may happen after precompilation, so it cannot be baked into the executable.
        JssrComponent.REGISTRY.remove("E2eLabel");
        JssrPrecompiler.compile(SimplePage.class);
        JssrComponent.register("E2eLabel", Label.class);

        assertEquals("<main><b>Alice</b></main>", get("/precompiled-tags/simple"));
        assertCompiled(SimplePage.class, Label.class);
    }

    @Test
    void rendersPairedNestedTagsAndPreservesObjectPropsAcrossRequests() throws Exception {
        assertEquals("<section><h1>Alice &amp; Bob</h1><ul><li>Alice &amp; Bob</li><li>Carol</li></ul></section>",
                get("/precompiled-tags/composed?name=Alice%20%26%20Bob"));
        assertEquals("<section><h1>Dana</h1><ul><li>Dana</li><li>Carol</li></ul></section>",
                get("/precompiled-tags/composed?name=Dana"));
        assertCompiled(ComposedPage.class, Panel.class, Names.class);
    }

    private String get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20)).header("Accept", "text/html").GET().build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        return response.body();
    }

    @SafeVarargs
    private static void assertCompiled(Class<? extends JssrComponent>... types) {
        for (Class<? extends JssrComponent> type : types) {
            assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(type), type.getSimpleName());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({JssrMvcConfig.class, TagController.class})
    public static class Application {}

    @RestController
    public static class TagController {
        @GetMapping(value = "/precompiled-tags/simple", produces = "text/html")
        public JssrComponent simple() { return new SimplePage(); }

        @GetMapping(value = "/precompiled-tags/composed", produces = "text/html")
        public JssrComponent composed(@RequestParam("name") String name) {
            return new ComposedPage(name, List.of(name, "Carol"));
        }
    }

    public record SimplePage() implements JssrComponent {
        public String render() { return "<main><E2eLabel name=\"Alice\" /></main>"; }
    }

    public record Label(String name) implements JssrComponent {
        public String render() { return "<b>${name}</b>"; }
    }

    public record ComposedPage(String title, List<String> names) implements JssrComponent {
        public String render() {
            return "<E2ePanel><h1>${title}</h1><E2eNames names=\"${names}\" /></E2ePanel>";
        }
    }

    public record Panel(RawHtml children) implements JssrComponent {
        public String render() { return "<section>${children}</section>"; }
    }

    public record Names(List<String> names) implements JssrComponent {
        public String render() { return "<ul>@for (name : names) {<li>${name}</li>}</ul>"; }
    }
}
