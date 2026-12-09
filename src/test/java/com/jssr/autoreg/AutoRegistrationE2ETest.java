package com.jssr.autoreg;

import com.jssr.core.JssrComponent;
import com.jssr.core.compiler.CompilationFailureMode;
import com.jssr.core.compiler.JssrPrecompiler;
import com.jssr.spring.EnableJssr;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = AutoRegistrationE2ETest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class AutoRegistrationE2ETest {
    @LocalServerPort int port;
    @Autowired ApplicationContext context;
    static final AtomicInteger CONSTRUCTIONS = new AtomicInteger();

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void discoversWithoutConstructingAndRendersRepeatedHttpRequests(boolean compiled) throws Exception {
        assertSame(AutoGreeting.class, com.jssr.core.Jssr.registeredComponent("AutoGreeting"));
        assertTrue(context.getBeansOfType(AutoGreeting.class).isEmpty());
        // Only requests from the previous parameterized invocation may have constructed records.
        int before = CONSTRUCTIONS.get();
        boolean previous = JssrPrecompiler.isGlobalPrecompilationEnabled();
        var mode = JssrPrecompiler.getFailureMode();
        JssrPrecompiler.enableGlobalPrecompilation(compiled);
        JssrPrecompiler.setFailureMode(CompilationFailureMode.FAIL_FAST);
        try {
            assertEquals("<main><b>Alice &amp; Bob</b></main>", get("Alice%20%26%20Bob"));
            assertEquals("<main><b>Dana</b></main>", get("Dana"));
            var direct = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                    URI.create("http://localhost:" + port + "/annotated")).timeout(Duration.ofSeconds(20)).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, direct.statusCode());
            assertEquals("<b>Direct &amp; annotated</b>", direct.body());
            assertTrue(CONSTRUCTIONS.get() >= before + 3);
            assertSame(AutoGreeting.class, com.jssr.core.Jssr.registeredComponent("AutoGreeting"));
        } finally {
            JssrPrecompiler.enableGlobalPrecompilation(previous);
            JssrPrecompiler.setFailureMode(mode);
            JssrPrecompiler.clearCache();
        }
    }

    private String get(String name) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/auto?name=" + name))
                .timeout(Duration.ofSeconds(20)).header("Accept", "text/html").build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        return response.body();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableJssr
    @Import(Controller.class)
    public static class Application {
        public Application() {
            // Registration has already run before application beans are constructed.
            assertSame(AutoGreeting.class, com.jssr.core.Jssr.registeredComponent("AutoGreeting"));
            assertEquals(0, CONSTRUCTIONS.get());
        }
    }

    @RestController
    public static class Controller {
        @GetMapping(value = "/annotated", produces = "text/html")
        public AutoGreeting annotated() { return new AutoGreeting("Direct & annotated"); }

        @GetMapping(value = "/auto", produces = "text/html")
        public JssrComponent page(@RequestParam("name") String name) { return new AutoPage(name); }
    }

    public record AutoPage(String name) implements JssrComponent {
        public String render() { return "<main><AutoGreeting name=\"${name}\" /></main>"; }
    }

    @com.jssr.annotation.JssrComponent
    public record AutoGreeting(String name) {
        public AutoGreeting { CONSTRUCTIONS.incrementAndGet(); }
        public String render() { return "<b>${name}</b>"; }
    }
}
