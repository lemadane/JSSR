package com.jssr.e2e;

import com.jssr.core.JssrComponent;
import com.jssr.core.compiler.CompilationFailureMode;
import com.jssr.core.compiler.CompilationStatus;
import com.jssr.core.compiler.JssrPrecompiler;
import com.jssr.spring.JssrMvcConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = PrecompiledTemplateOverrideE2ETest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class PrecompiledTemplateOverrideE2ETest {
    @LocalServerPort
    private int port;
    private boolean previousPrecompilation;
    private CompilationFailureMode previousFailureMode;
    private Class<? extends JssrComponent> previousTag;

    @BeforeEach
    void enablePrecompilation() {
        previousPrecompilation = JssrPrecompiler.isGlobalPrecompilationEnabled();
        previousFailureMode = JssrPrecompiler.getFailureMode();
        JssrPrecompiler.clearCache();
        JssrPrecompiler.setFailureMode(CompilationFailureMode.FAIL_FAST);
        JssrPrecompiler.enableGlobalPrecompilation(true);
        previousTag = JssrComponent.REGISTRY.put("E2eOverrideLabel", Label.class);
        JssrPrecompiler.compile(Page.class);
    }

    @AfterEach
    void restoreRenderer() {
        if (previousTag == null) JssrComponent.REGISTRY.remove("E2eOverrideLabel");
        else JssrComponent.register("E2eOverrideLabel", previousTag);
        JssrPrecompiler.enableGlobalPrecompilation(previousPrecompilation);
        JssrPrecompiler.setFailureMode(previousFailureMode);
        JssrPrecompiler.clearCache();
    }

    @Test
    void helperHonorsEachOverrideWithoutReplacingCachedDefaultTemplate() throws Exception {
        var executable = JssrPrecompiler.compile(Page.class);
        assertEquals("<h1>Alice &amp; Bob</h1>", get("/override/helper?variant=first"));
        assertEquals("<aside>Alice &amp; Bob</aside>", get("/override/helper?variant=second"));
        assertEquals("<p>Default: Alice &amp; Bob</p>", get("/override/default"));
        assertEquals("<p>Default: Alice &amp; Bob</p>", get("/override/null"));
        assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(Page.class));
        assertSame(executable, JssrPrecompiler.compile(Page.class));
    }

    @Test
    void explicitTemplatePreservesLocalScopeControlFlowAndChildTags() throws Exception {
        assertEquals("<section><b>Local &amp; value</b></section>", get("/override/scoped"));
        assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(Label.class));
        assertTrue(JssrPrecompiler.isGlobalPrecompilationEnabled());
    }

    @ParameterizedTest
    @ValueSource(strings = {"empty", "blank"})
    void emptyAndBlankOverridesDoNotFallBackToDefaultTemplate(String variant) throws Exception {
        assertEquals(variant.equals("empty") ? "" : "  ", get("/override/helper?variant=" + variant));
    }

    private String get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20)).header("Accept", "text/html").GET().build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        return response.body();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({JssrMvcConfig.class, OverrideController.class})
    public static class Application {}

    @RestController
    public static class OverrideController {
        @GetMapping(value = "/override/helper", produces = "text/html")
        public String helper(@RequestParam("variant") String variant) {
            String template = switch (variant) {
                case "first" -> "<h1>${name}</h1>";
                case "second" -> "<aside>${name}</aside>";
                case "empty" -> "";
                case "blank" -> "  ";
                default -> throw new IllegalArgumentException("Unknown test variant");
            };
            return new Page("Alice & Bob", false).render(template);
        }

        @GetMapping(value = "/override/scoped", produces = "text/html")
        public String scoped() {
            return JssrComponent.render(new Page("record value", false),
                    Map.of("name", "Local & value", "active", true),
                    "@if (active) {<section><E2eOverrideLabel name=\"${name}\" /></section>} @else {<p>Hidden</p>}");
        }

        @GetMapping(value = "/override/default", produces = "text/html")
        public JssrComponent defaultPage() { return new Page("Alice & Bob", false); }

        @GetMapping(value = "/override/null", produces = "text/html")
        public String nullOverride() { return new Page("Alice & Bob", false).render((String) null); }
    }

    public record Page(String name, boolean active) implements JssrComponent {
        public String render() { return "<p>Default: ${name}</p>"; }
    }

    public record Label(String name) implements JssrComponent {
        public String render() { return "<b>${name}</b>"; }
    }
}
