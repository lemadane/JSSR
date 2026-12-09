package com.jssr.e2e;

import com.jssr.core.JssrComponent;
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
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = PrecompiledScopeE2ETest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class PrecompiledScopeE2ETest {
    @LocalServerPort
    private int port;
    private boolean previousPrecompilation;
    private CompilationFailureMode previousFailureMode;

    @BeforeEach
    void enablePrecompilation() {
        previousPrecompilation = JssrPrecompiler.isGlobalPrecompilationEnabled();
        previousFailureMode = JssrPrecompiler.getFailureMode();
        JssrPrecompiler.clearCache();
        JssrPrecompiler.setFailureMode(CompilationFailureMode.FAIL_FAST);
        JssrPrecompiler.enableGlobalPrecompilation(true);
    }

    @AfterEach
    void restoreRenderer() {
        JssrPrecompiler.enableGlobalPrecompilation(previousPrecompilation);
        JssrPrecompiler.setFailureMode(previousFailureMode);
        JssrPrecompiler.clearCache();
    }

    @Test
    void loopBindingsOverrideFieldsInTextAndAttributesIncludingNull() throws Exception {
        assertPage("/scope/loop", LoopPage.class,
                "<p>outer</p><ul><li title=\"one &amp; two\">one &amp; two</li>"
                        + "<li title=\"\"></li><li title=\"three\">three</li></ul><p>outer</p>");
    }

    @Test
    void nestedLoopUsesLocallyBoundCollectionInsteadOfRecordField() throws Exception {
        assertPage("/scope/nested", NestedPage.class,
                "<ul><li>one</li><li>two</li><li>three</li></ul><p>outer</p>");
    }

    @Test
    void booleanAttributeUsesLocalValueAndTypeInsteadOfStringField() throws Exception {
        assertPage("/scope/attribute", AttributePage.class,
                "<input checked /><input  /><p>outer</p>");
    }

    @Test
    void patternBindingOverridesFieldOnlyInsideMatchingBranch() throws Exception {
        assertPage("/scope/pattern", PatternPage.class,
                "<b>local &amp; value</b><p>outer</p>");
    }

    private void assertPage(String path, Class<? extends JssrComponent> type, String expected) throws Exception {
        var executable = JssrPrecompiler.compile(type);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20)).header("Accept", "text/html").GET().build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        assertEquals(expected, response.body());
        assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(type));
        assertSame(executable, JssrPrecompiler.compile(type));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({JssrMvcConfig.class, ScopeController.class})
    public static class Application {}

    @RestController
    public static class ScopeController {
        @GetMapping(value = "/scope/loop", produces = "text/html")
        public JssrComponent loop() {
            return new LoopPage("outer", Arrays.asList("one & two", null, "three"));
        }

        @GetMapping(value = "/scope/nested", produces = "text/html")
        public JssrComponent nested() {
            return new NestedPage(List.of("wrong"), List.of(List.of("one", "two"), List.of("three")), "outer");
        }

        @GetMapping(value = "/scope/attribute", produces = "text/html")
        public JssrComponent attribute() {
            return new AttributePage("outer", List.of(true, false));
        }

        @GetMapping(value = "/scope/pattern", produces = "text/html")
        public JssrComponent pattern() {
            return new PatternPage("outer", "local & value");
        }
    }

    public record LoopPage(String item, List<String> items) implements JssrComponent {
        public String render() {
            return "<p>${item}</p><ul>@for (item : items) {<li title=\"${item}\">${item}</li>}</ul><p>${item}</p>";
        }
    }

    public record NestedPage(List<String> items, List<List<String>> groups, String item) implements JssrComponent {
        public String render() {
            return "<ul>@for (items : groups) {@for (item : items) {<li>${item}</li>}}</ul><p>${item}</p>";
        }
    }

    public record AttributePage(String checked, List<Boolean> flags) implements JssrComponent {
        public String render() {
            return "@for (checked : flags) {<input ${checked} />}<p>${checked}</p>";
        }
    }

    public record PatternPage(String item, Object value) implements JssrComponent {
        public String render() {
            return "@if (value instanceof String item) {<b>${item}</b>}<p>${item}</p>";
        }
    }
}
