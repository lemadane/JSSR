package com.jssr.annotationtest;

import com.jssr.annotation.JssrComponent;
import com.jssr.core.Jssr;
import com.jssr.core.RawHtml;
import com.jssr.core.compiler.CompilationFailureMode;
import com.jssr.core.compiler.CompilationStatus;
import com.jssr.core.compiler.JssrPrecompiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class AnnotationComponentsTest {
    @JssrComponent
    public record AnnotatedGreeting(String name) {
        public String render() { return "<b>${name}</b>"; }
    }

    @JssrComponent
    public record AnnotatedPanel(RawHtml children) {
        public String render() { return "<section>${children}</section>"; }
    }

    public record LegacyChild(String name) implements com.jssr.core.JssrComponent {
        public String render() { return "<i>${name}</i>"; }
    }

    @JssrComponent
    public record AnnotatedPage(List<String> names) {
        public String render() {
            return "<AnnotatedPanel>@for (name : names) {<AnnotatedGreeting name=\"${name}\" />"
                    + "<LegacyChild name=\"${name}\" />}</AnnotatedPanel>";
        }
    }

    public record LegacyPage(AnnotatedGreeting child) implements com.jssr.core.JssrComponent {
        public String render() { return "<main>${child}<span title=\"${child}\"></span></main>"; }
    }

    @JssrComponent
    public record DynamicPage(boolean alternate, String name) {
        public String render() { return alternate ? "<h2>${name}</h2>" : "<h1>${name}</h1>"; }
    }

    @JssrComponent
    public record UnsafePage(String url) {
        public String render() { return "<a href=\"${url}\">bad</a>"; }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void bothStylesComposeWithTheSameEscapingAndControlFlow(boolean compiled) {
        boolean previous = JssrPrecompiler.isGlobalPrecompilationEnabled();
        var mode = JssrPrecompiler.getFailureMode();
        JssrPrecompiler.enableGlobalPrecompilation(compiled);
        JssrPrecompiler.setFailureMode(CompilationFailureMode.FAIL_FAST);
        Jssr.register("AnnotatedGreeting", AnnotatedGreeting.class);
        Jssr.register("AnnotatedPanel", AnnotatedPanel.class);
        Jssr.register("LegacyChild", LegacyChild.class);
        try {
            assertEquals("<section><b>A &amp; B</b><i>A &amp; B</i><b>C</b><i>C</i></section>",
                    Jssr.render(new AnnotatedPage(List.of("A & B", "C"))));
            assertEquals("<main><b>&lt;Alice&gt;</b><span title=\"&lt;b&gt;&amp;lt;Alice&amp;gt;&lt;/b&gt;\"></span></main>",
                    Jssr.render(new LegacyPage(new AnnotatedGreeting("<Alice>"))));
            assertEquals("<h2>first</h2>", Jssr.render(new DynamicPage(true, "first")));
            assertEquals("<h1>second</h1>", Jssr.render(new DynamicPage(false, "second")));
            assertEquals("<b>Local</b>", com.jssr.core.JssrComponent.render(new AnnotatedGreeting("Field"), Map.of("name", "Local")));
            assertThrows(IllegalArgumentException.class, () -> Jssr.render(new UnsafePage("javascript:alert(1)")));
            if (compiled) assertEquals(CompilationStatus.COMPILED, JssrPrecompiler.status(AnnotatedGreeting.class));
        } finally {
            Jssr.unregister("AnnotatedGreeting");
            Jssr.unregister("AnnotatedPanel");
            Jssr.unregister("LegacyChild");
            JssrPrecompiler.enableGlobalPrecompilation(previous);
            JssrPrecompiler.setFailureMode(mode);
            JssrPrecompiler.clearCache();
        }
    }

    @Test
    void annotationsDoNotMakeArbitraryObjectsRenderable() {
        assertThrows(IllegalArgumentException.class, () -> Jssr.render(new Object()));
        assertThrows(IllegalArgumentException.class, () -> Jssr.register("Object", Object.class));
    }

    @Test
    void batchPrecompilationAcceptsBothStyles() {
        var report = JssrPrecompiler.precompileAll(List.of(AnnotatedGreeting.class, LegacyChild.class));
        assertEquals(2, report.compiledCount());
        assertEquals(CompilationStatus.COMPILED, report.details().get(AnnotatedGreeting.class));
    }
    @JssrComponent
    public record MissingRender() {}

    @JssrComponent
    public record StaticRender() {
        public static String render() { return "invalid"; }
    }

    @JssrComponent
    public record ThrowingRender() {
        public String render() { throw new IllegalArgumentException("user-render-error"); }
    }

    @Test
    void runtimeContractValidationWorksWhenAnnotationProcessingIsDisabled() {
        assertThrows(IllegalArgumentException.class, () -> Jssr.render(new MissingRender()));
        assertThrows(IllegalArgumentException.class, () -> Jssr.register("Invalid", StaticRender.class));
        assertNull(Jssr.registeredComponent("Invalid"));
        assertEquals("user-render-error", assertThrows(IllegalArgumentException.class,
                () -> Jssr.render(new ThrowingRender())).getMessage());
    }

    @Test
    void discoveryConflictsAreAtomicAcrossBothDeclarationStyles() {
        Jssr.register("MixedConflict", AnnotatedGreeting.class);
        try {
            assertThrows(IllegalStateException.class, () -> com.jssr.core.ComponentTypes.registerDiscovered(
                    Map.of("MixedConflict", LegacyChild.class, "NotPartiallyRegistered", AnnotatedPanel.class)));
            assertSame(AnnotatedGreeting.class, Jssr.registeredComponent("MixedConflict"));
            assertNull(Jssr.registeredComponent("NotPartiallyRegistered"));
        } finally {
            Jssr.unregister("MixedConflict");
        }
    }

}
