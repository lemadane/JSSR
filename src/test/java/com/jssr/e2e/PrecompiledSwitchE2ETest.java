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
import org.junit.jupiter.params.provider.CsvSource;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = PrecompiledSwitchE2ETest.Application.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class PrecompiledSwitchE2ETest {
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
    @CsvSource({"admin,<b>Admin</b>", "member,<b>Member</b>",
            "trial,<i>Trial</i><b>Member</b>", "unknown,<b>Guest</b>"})
    void rendersCaseBreaksDefaultBreaksAndIntentionalFallthrough(String role, String expected) throws Exception {
        assertPage("/switch/basic?role=" + role, SwitchPage.class, expected + "<p>After</p>");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void conditionalBreakExitsSwitchWithoutReturningFromTemplate(boolean stopEarly) throws Exception {
        assertPage("/switch/conditional?stop=" + stopEarly, ConditionalPage.class,
                "<b>Admin</b>" + (stopEarly ? "" : "<i>Details</i>") + "<p>After</p>");
    }

    @Test
    void nestedBreaksTargetNearestLoopOrSwitchAndPreserveLiteralText() throws Exception {
        assertPage("/switch/nested", NestedPage.class,
                "<code>break;</code><b>one</b><i>After loop</i><u>Inner</u><i>After inner</i><p>After</p>");
    }

    @Test
    void continueInsideSwitchTargetsEnclosingForLoop() throws Exception {
        assertPage("/switch/continue", ContinuePage.class,
                "<b>Admin</b><i>admin</i><b>Guest</b><i>unknown</i><p>After</p>");
    }

    private void assertPage(String path, Class<? extends JssrComponent> type, String expected) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20)).header("Accept", "text/html").GET().build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        assertEquals(expected, response.body());
        assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(type));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({JssrMvcConfig.class, SwitchController.class})
    public static class Application {}

    @RestController
    public static class SwitchController {
        @GetMapping(value = "/switch/basic", produces = "text/html")
        public JssrComponent basic(@RequestParam("role") String role) { return new SwitchPage(role); }

        @GetMapping(value = "/switch/conditional", produces = "text/html")
        public JssrComponent conditional(@RequestParam("stop") boolean stop) { return new ConditionalPage("admin", stop); }

        @GetMapping(value = "/switch/nested", produces = "text/html")
        public JssrComponent nested() { return new NestedPage("admin", "x", List.of("one", "two")); }

        @GetMapping(value = "/switch/continue", produces = "text/html")
        public JssrComponent continuePage() { return new ContinuePage(List.of("skip", "admin", "unknown")); }
    }

    public record SwitchPage(String role) implements JssrComponent {
        public String render() {
            return "@switch (role) {"
                    + "@case ('admin') {<b>Admin</b>@break}"
                    + "@case ('trial') {<i>Trial</i>}"
                    + "@case ('member') {<b>Member</b>@break}"
                    + "@default {<b>Guest</b>@break}}<p>After</p>";
        }
    }

    public record ConditionalPage(String role, boolean stopEarly) implements JssrComponent {
        public String render() {
            return "@switch (role) {@case ('admin') {<b>Admin</b>@if (stopEarly) {@break}<i>Details</i>@break}"
                    + "@default {<b>Guest</b>@break}}<p>After</p>";
        }
    }

    public record NestedPage(String role, String inner, List<String> items) implements JssrComponent {
        public String render() {
            return "@switch (role) {@case ('admin') {<code>break;</code>"
                    + "@for (item : items) {<b>${item}</b>@break}<i>After loop</i>"
                    + "@switch (inner) {@case ('x') {<u>Inner</u>@break}@default {<u>Other</u>@break}}"
                    + "<i>After inner</i>@break}@default {<b>Guest</b>@break}}<p>After</p>";
        }
    }

    public record ContinuePage(List<String> roles) implements JssrComponent {
        public String render() {
            return "@for (role : roles) {@switch (role) {"
                    + "@case ('skip') {@continue}@case ('admin') {<b>Admin</b>@break}"
                    + "@default {<b>Guest</b>@break}}<i>${role}</i>}<p>After</p>";
        }
    }
}
