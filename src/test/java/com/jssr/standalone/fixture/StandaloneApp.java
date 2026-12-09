package com.jssr.standalone.fixture;

import com.jssr.core.JssrComponent;
import com.jssr.core.compiler.CompilationFailureMode;
import com.jssr.core.compiler.JssrPrecompiler;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/** Launched in a separate JVM with only JSSR and this fixture on its classpath. */
public class StandaloneApp {
    public static void main(String[] args) throws Exception {
        try {
            Class.forName("org.springframework.context.ApplicationContext");
            throw new AssertionError("This test must not have Spring on its classpath");
        } catch (ClassNotFoundException expected) { }
        JssrComponent.registerPackage(StandaloneApp.class);
        JssrComponent.registerPackage("com.jssr.standalone.fixture");
        if (System.getProperty("jssr.fixture.initialized") != null) {
            throw new AssertionError("Discovery initialized a component");
        }
        if (com.jssr.core.Jssr.registeredComponent("StandaloneGreeting") != StandaloneGreeting.class) {
            throw new AssertionError("Discovery did not register the child component");
        }
        if (JssrComponent.REGISTRY.containsKey("PrivateComponent")) {
            throw new AssertionError("Private records must not be registered");
        }
        JssrPrecompiler.enableGlobalPrecompilation(Boolean.parseBoolean(args[0]));
        JssrPrecompiler.setFailureMode(CompilationFailureMode.FAIL_FAST);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                String name = exchange.getRequestURI().getPath().substring(1);
                byte[] html = JssrComponent.render(new StandalonePage(name)).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
                exchange.sendResponseHeaders(200, html.length);
                exchange.getResponseBody().write(html);
            } finally {
                exchange.close();
            }
        });
        server.start();
        System.out.println("PORT=" + server.getAddress().getPort());
    }

    public record StandalonePage(String name) implements JssrComponent {
        public String render() { return "<main><StandaloneGreeting name=\"${name}\" /></main>"; }
    }

    @com.jssr.annotation.JssrComponent
    public record StandaloneGreeting(String name) {
        static { System.setProperty("jssr.fixture.initialized", "true"); }
        public String render() { return "<h1>Hello, ${name}!</h1>"; }
    }

    private record PrivateComponent() implements JssrComponent {
        public String render() { return "private"; }
    }
}
