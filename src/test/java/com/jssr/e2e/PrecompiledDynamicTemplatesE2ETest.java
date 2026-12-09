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

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = PrecompiledDynamicTemplatesE2ETest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class PrecompiledDynamicTemplatesE2ETest {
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

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rendersInstanceSelectedBranchRegardlessOfRequestOrder(boolean firstActive) throws Exception {
        var executable = JssrPrecompiler.compile(ConditionalPage.class);
        for (boolean active : new boolean[]{firstActive, !firstActive, firstActive}) {
            assertEquals("<p>Alice &amp; Bob: " + (active ? "Active" : "Inactive") + "</p>",
                    get("/dynamic-template/conditional?active=" + active + "&name=Alice%20%26%20Bob"));
        }
        assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(ConditionalPage.class));
        assertSame(executable, JssrPrecompiler.compile(ConditionalPage.class));
    }

    @Test
    void rendersConcatenatedInstanceValuesWithoutFreezingDefaultsOrFirstRequest() throws Exception {
        var executable = JssrPrecompiler.compile(CountPage.class);
        for (int count : new int[]{7, 0, 42, 7}) {
            assertEquals("<p>Count: " + count + "</p>", get("/dynamic-template/count?count=" + count));
        }
        assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(CountPage.class));
        assertSame(executable, JssrPrecompiler.compile(CountPage.class));
    }

    @Test
    void handlesNullAndBlankTemplatesBetweenNonemptyResponses() throws Exception {
        var executable = JssrPrecompiler.compile(OptionalPage.class);
        assertEquals("<p>Visible</p>", get("/dynamic-template/optional?mode=1"));
        assertEquals("", get("/dynamic-template/optional?mode=2"));
        assertEquals("  ", get("/dynamic-template/optional?mode=3"));
        assertEquals("<p>Default</p>", get("/dynamic-template/optional?mode=0"));
        assertEquals("<p>Visible</p>", get("/dynamic-template/optional?mode=1"));
        assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(OptionalPage.class));
        assertSame(executable, JssrPrecompiler.compile(OptionalPage.class));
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
    @Import({JssrMvcConfig.class, TemplateController.class})
    public static class Application {}

    @RestController
    public static class TemplateController {
        @GetMapping(value = "/dynamic-template/conditional", produces = "text/html")
        public JssrComponent conditional(@RequestParam("active") boolean active, @RequestParam("name") String name) {
            return new ConditionalPage(active, name);
        }

        @GetMapping(value = "/dynamic-template/count", produces = "text/html")
        public JssrComponent count(@RequestParam("count") int count) { return new CountPage(count); }

        @GetMapping(value = "/dynamic-template/optional", produces = "text/html")
        public JssrComponent optional(@RequestParam("mode") int mode) { return new OptionalPage(mode); }
    }

    public record ConditionalPage(boolean active, String name) implements JssrComponent {
        public String render() {
            return active ? "<p>${name}: Active</p>" : "<p>${name}: Inactive</p>";
        }
    }

    public record CountPage(int count) implements JssrComponent {
        public String render() { return "<p>Count: " + count + "</p>"; }
    }

    public record OptionalPage(int mode) implements JssrComponent {
        public String render() {
            return switch (mode) {
                case 1 -> "<p>Visible</p>";
                case 2 -> null;
                case 3 -> "  ";
                default -> "<p>Default</p>";
            };
        }
    }
}
