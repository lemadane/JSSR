package com.jssr.test.app;

import com.jssr.core.JssrComponent;
import com.jssr.core.compiler.CompilationStatus;
import com.jssr.core.compiler.JssrPrecompiler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class TestController {

    @GetMapping(value = "/test-discovery", produces = "text/html")
    public JssrComponent testDiscovery() { return new DiscoveredPage(); }

    public record DiscoveredPage() implements JssrComponent {
        public String render() { return "<main><UserCard name=\"Discovered\" active=\"true\" /></main>"; }
    }

    @GetMapping("/test-render")
    public Map<String, Object> testRender() {
        UserCard card = new UserCard("Alice", true);
        String html = com.jssr.core.Jssr.renderPrecompiled(card);
        CompilationStatus status = JssrPrecompiler.status(UserCard.class);

        return Map.of(
            "html", html,
            "status", status.name()
        );
    }
}
