package com.jssr.processor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import java.util.Set;

/** Optional JDK-only compile-time validation of annotation-based components. */
@SupportedAnnotationTypes("com.jssr.annotation.JssrComponent")
public final class JssrComponentProcessor extends AbstractProcessor {
    @Override public SourceVersion getSupportedSourceVersion() { return SourceVersion.latestSupported(); }

    @Override public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
        for (TypeElement annotation : annotations) {
            for (Element element : round.getElementsAnnotatedWith(annotation)) {
                if (element.getKind() != ElementKind.RECORD) {
                    error(element, "@JssrComponent requires a public record");
                    continue;
                }
                for (Element enclosing = element; enclosing instanceof TypeElement; enclosing = enclosing.getEnclosingElement()) {
                    if (!enclosing.getModifiers().contains(Modifier.PUBLIC)) {
                        error(element, "@JssrComponent records and their enclosing types must be public");
                        break;
                    }
                }
                ExecutableElement render = null;
                for (Element member : element.getEnclosedElements()) {
                    if (member.getKind() == ElementKind.METHOD && member.getSimpleName().contentEquals("render")
                            && ((ExecutableElement) member).getParameters().isEmpty()) {
                        render = (ExecutableElement) member;
                        break;
                    }
                }
                var types = processingEnv.getTypeUtils();
                var elements = processingEnv.getElementUtils();
                if (render == null || !render.getModifiers().contains(Modifier.PUBLIC)
                        || render.getModifiers().contains(Modifier.STATIC)
                        || !types.isSameType(render.getReturnType(), elements.getTypeElement("java.lang.String").asType())) {
                    error(element, "@JssrComponent must declare public String render() with no arguments");
                    continue;
                }
                for (var thrown : render.getThrownTypes()) {
                    if (!types.isSubtype(thrown, elements.getTypeElement("java.lang.RuntimeException").asType())
                            && !types.isSubtype(thrown, elements.getTypeElement("java.lang.Error").asType())) {
                        error(render, "@JssrComponent render() cannot declare checked exceptions");
                    }
                }
            }
        }
        return true;
    }

    private void error(Element element, String message) {
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }
}
