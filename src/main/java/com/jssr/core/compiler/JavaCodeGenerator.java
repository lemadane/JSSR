package com.jssr.core.compiler;

import com.jssr.core.JssrComponent;
import com.jssr.core.ComponentTypes;
import com.jssr.core.compiler.ast.TemplateNode;
import com.jssr.core.compiler.ast.TemplateParser;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * AST-driven Java source code generator for JSSR precompiled JVM bytecode templates.
 * Emits direct Java rendering statements from TemplateNode AST trees while enforcing
 * 100% security context parity with the interpreted rendering engine.
 */
public final class JavaCodeGenerator {
    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final Pattern CUSTOM_TAG = Pattern.compile("<[A-Z][A-Za-z0-9]*(?=[\\s/>])");

    /**
     * Generate a unique class name for a compiled template.
     *
     * @return Generated class name
     */
    public static String generateUniqueClassName() {
        return "JssrTemplate_Gen_" + System.currentTimeMillis() + "_" + COUNTER.incrementAndGet();
    }

    /**
     * Generate Java source code for a JSSR component class using AST compilation.
     *
     * @param componentClass Interface-based or annotation-based component class
     * @param className Simple name for the generated class
     * @return Full Java source code string
     */
    public String generateClassSource(Class<?> componentClass, String className) {
        String extractedTemplate = tryExtractTemplate(componentClass);

        StringBuilder sb = new StringBuilder();
        sb.append("package com.jssr.core.compiler.generated;\n\n");
        sb.append("import com.jssr.core.JssrComponent;\n");
        sb.append("import com.jssr.core.compiler.CompiledTemplateExecutable;\n");
        sb.append("import java.util.Map;\n");
        sb.append("import java.util.Collections;\n\n");
        sb.append("public final class ").append(className).append(" implements CompiledTemplateExecutable {\n");
        sb.append("    @Override public void render(JssrComponent component, Map<String, Object> scope, StringBuilder sb) { render((Object) component, scope, sb); }\n");
        sb.append("    @Override\n");
        sb.append("    public void render(Object component, Map<String, Object> localScope, StringBuilder sb) {\n");
        sb.append("        if (component == null) return;\n");
        sb.append("        String rawHtml = com.jssr.core.ComponentTypes.template(component);\n");
        sb.append("        if (rawHtml == null || rawHtml.isBlank()) {\n");
        sb.append("            if (rawHtml != null) sb.append(rawHtml);\n");
        sb.append("            return;\n");
        sb.append("        }\n");
        sb.append("        StringBuilder content = new StringBuilder();\n");
        sb.append("        Map<String, Object> scope = (localScope == null) ? Collections.emptyMap() : localScope;\n");
        sb.append("        renderContent(component, scope, rawHtml, content);\n");
        sb.append("        sb.append(JssrComponent.processCustomTags(content.toString()));\n");
        sb.append("    }\n\n");
        sb.append("    private void renderContent(Object component, Map<String, Object> scope, String rawHtml, StringBuilder sb) {\n");

        // Custom-tag props need the shared interpolator's object bindings and paired-body
        // handling. Detect syntax rather than registry entries so late registration works.
        if (extractedTemplate != null && !CUSTOM_TAG.matcher(extractedTemplate).find()) {
            // Extraction is only a sample: Java code in render() may choose a different
            // template for each instance. Reuse the AST only for the exact sampled text.
            sb.append("        if (!\"").append(escapeJavaString(extractedTemplate)).append("\".equals(rawHtml)) {\n");
            sb.append("            renderDynamic(component, scope, rawHtml, sb);\n");
            sb.append("            return;\n");
            sb.append("        }\n");
            boolean canDirectCast = isAccessibleFromGenerated(componentClass);
            if (canDirectCast) {
                String canonicalName = componentClass.getCanonicalName();
                sb.append("        ").append(canonicalName).append(" c = (").append(canonicalName).append(") component;\n");
            }
            Map<String, Class<?>> recordFields = canDirectCast ? getRecordFieldTypes(componentClass) : Collections.emptyMap();
            List<TemplateNode> ast = TemplateParser.parse(extractedTemplate);

            AtomicInteger varSeq = new AtomicInteger();
            generateNodeStatements(ast, componentClass, recordFields, canDirectCast, sb, "scope", "        ", varSeq, null, null);
        } else {
            // Shared template pipeline for custom tags and non-extractable definitions.
            sb.append("        renderDynamic(component, scope, rawHtml, sb);\n");
        }

        sb.append("    }\n\n");
        sb.append("    private void renderDynamic(Object component, Map<String, Object> scope, String rawHtml, StringBuilder sb) {\n");
        sb.append("        String controlFlowProcessed = JssrComponent.processControlFlow(component, scope, rawHtml);\n");
        sb.append("        String interpolatedHtml = JssrComponent.interpolateVariables(component, scope, controlFlowProcessed);\n");
        sb.append("        if (interpolatedHtml != null) sb.append(interpolatedHtml);\n");
        sb.append("    }\n");
        sb.append("}\n");

        return sb.toString();
    }

    private void generateNodeStatements(
            List<TemplateNode> nodes,
            Class<?> componentClass,
            Map<String, Class<?>> recordFields,
            boolean canDirectCast,
            StringBuilder sb,
            String currentScopeVar,
            String indent,
            AtomicInteger varSeq,
            String breakTarget,
            String continueTarget
    ) {
        for (int idx = 0; idx < nodes.size(); idx++) {
            TemplateNode node = nodes.get(idx);
            if (node instanceof TemplateNode.StaticTextNode staticText) {
                if (!staticText.text().isEmpty()) {
                    sb.append(indent).append("sb.append(\"")
                            .append(escapeJavaString(staticText.text()))
                            .append("\");\n");
                }
            } else if (node instanceof TemplateNode.InterpolationNode interp) {
                String expr = interp.expression();
                String activeAttr = interp.activeAttribute() == null ? "" : interp.activeAttribute();
                boolean mayShadowField = canDirectCast && recordFields.containsKey(expr)
                        && !interp.inScript() && !interp.inStyle() && !interp.inComment();
                String outerIndent = indent;
                if (mayShadowField) {
                    // A local binding owns both the value and its type, even when its value is null.
                    sb.append(indent).append("if (").append(currentScopeVar).append(".containsKey(\"")
                            .append(escapeJavaString(expr)).append("\")) {\n");
                    generateResolvedInterpolation(interp, sb, currentScopeVar, indent + "    ");
                    sb.append(indent).append("} else {\n");
                    indent += "    ";
                }

                if (interp.inScript()) {
                    sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectScriptInterpolation(\"")
                            .append(escapeJavaString(expr)).append("\");\n");
                } else if (interp.inStyle()) {
                    sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectStyleInterpolation(\"")
                            .append(escapeJavaString(expr)).append("\");\n");
                } else if (interp.inComment()) {
                    sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectCommentInterpolation(\"")
                            .append(escapeJavaString(expr)).append("\");\n");
                } else if (interp.inTag()) {
                    if (interp.quoteChar() == 0 && activeAttr.isEmpty()) {
                        if (canDirectCast && recordFields.containsKey(expr)) {
                            Class<?> type = recordFields.get(expr);
                            if (type != boolean.class && type != Boolean.class &&
                                !com.jssr.core.BooleanAttribute.class.isAssignableFrom(type) &&
                                !com.jssr.core.HtmlAttribute.class.isAssignableFrom(type)) {
                                sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectFreestandingAttribute(\"")
                                        .append(escapeJavaString(expr)).append("\", \"").append(type.getSimpleName()).append("\");\n");
                            }
                        } else {
                            int id = varSeq.incrementAndGet();
                            sb.append(indent).append("Object val_fs_").append(id)
                                    .append(" = JssrComponent.resolveProperty(component, ").append(currentScopeVar)
                                    .append(", \"").append(escapeJavaString(expr)).append("\").value();\n");
                            sb.append(indent).append("if (val_fs_").append(id).append(" != null && !(")
                                    .append("val_fs_").append(id).append(" instanceof Boolean || ")
                                    .append("val_fs_").append(id).append(" instanceof com.jssr.core.BooleanAttribute || ")
                                    .append("val_fs_").append(id).append(" instanceof com.jssr.core.HtmlAttribute)) {\n");
                            sb.append(indent).append("    com.jssr.core.compiler.JssrSecurity.rejectFreestandingAttribute(\"")
                                    .append(escapeJavaString(expr)).append("\", val_fs_").append(id).append(".getClass().getSimpleName());\n");
                            sb.append(indent).append("}\n");
                        }
                    } else if (interp.quoteChar() == 0 && !activeAttr.isEmpty()) {
                        sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectUnquotedAttribute(\"")
                                .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                    } else {
                        JssrSecurity.AttributeContext ctx = JssrSecurity.classifyAttribute(activeAttr);
                        switch (ctx) {
                            case SRCDOC -> sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectSrcdocAttribute(\"")
                                    .append(escapeJavaString(expr)).append("\");\n");
                            case FRAMEWORK_EXPRESSION -> sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectFrameworkAttribute(\"")
                                    .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                            case EVENT_HANDLER -> sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectEventHandlerAttribute(\"")
                                    .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                            case STYLE -> sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectStyleAttribute(\"")
                                    .append(escapeJavaString(expr)).append("\");\n");
                            case SRCSET -> {
                                if (canDirectCast && recordFields.containsKey(expr)) {
                                    Class<?> type = recordFields.get(expr);
                                    if (!com.jssr.core.SafeSrcSet.class.isAssignableFrom(type)) {
                                        sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectInvalidSrcSet(\"")
                                                .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                    }
                                } else {
                                    int id = varSeq.incrementAndGet();
                                    sb.append(indent).append("Object val_ss_").append(id)
                                            .append(" = JssrComponent.resolveProperty(component, ").append(currentScopeVar)
                                            .append(", \"").append(escapeJavaString(expr)).append("\").value();\n");
                                    sb.append(indent).append("if (val_ss_").append(id)
                                            .append(" != null && !(val_ss_").append(id).append(" instanceof com.jssr.core.SafeSrcSet)) {\n");
                                    sb.append(indent).append("    com.jssr.core.compiler.JssrSecurity.rejectInvalidSrcSet(\"")
                                            .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                    sb.append(indent).append("}\n");
                                }
                            }
                            case URL_LIST -> {
                                if (canDirectCast && recordFields.containsKey(expr)) {
                                    Class<?> type = recordFields.get(expr);
                                    if (!com.jssr.core.SafeUrlList.class.isAssignableFrom(type)) {
                                        sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectInvalidUrlList(\"")
                                                .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                    }
                                } else {
                                    int id = varSeq.incrementAndGet();
                                    sb.append(indent).append("Object val_ul_").append(id)
                                            .append(" = JssrComponent.resolveProperty(component, ").append(currentScopeVar)
                                            .append(", \"").append(escapeJavaString(expr)).append("\").value();\n");
                                    sb.append(indent).append("if (val_ul_").append(id)
                                            .append(" != null && !(val_ul_").append(id).append(" instanceof com.jssr.core.SafeUrlList)) {\n");
                                    sb.append(indent).append("    com.jssr.core.compiler.JssrSecurity.rejectInvalidUrlList(\"")
                                            .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                    sb.append(indent).append("}\n");
                                }
                            }
                            case URL -> {
                                if (canDirectCast && recordFields.containsKey(expr)) {
                                    Class<?> type = recordFields.get(expr);
                                    if (!com.jssr.core.SafeUrl.class.isAssignableFrom(type)) {
                                        sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectInvalidUrl(\"")
                                                .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                    }
                                } else {
                                    int id = varSeq.incrementAndGet();
                                    sb.append(indent).append("Object val_url_").append(id)
                                            .append(" = JssrComponent.resolveProperty(component, ").append(currentScopeVar)
                                            .append(", \"").append(escapeJavaString(expr)).append("\").value();\n");
                                    sb.append(indent).append("if (val_url_").append(id)
                                            .append(" != null && !(val_url_").append(id).append(" instanceof com.jssr.core.SafeUrl)) {\n");
                                    sb.append(indent).append("    com.jssr.core.compiler.JssrSecurity.rejectInvalidUrl(\"")
                                            .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                    sb.append(indent).append("}\n");
                                }
                            }
                            default -> {}
                        }

                        // For ALL attribute interpolations, reject RawHtml
                        if (!activeAttr.isEmpty()) {
                            if (canDirectCast && recordFields.containsKey(expr)) {
                                Class<?> type = recordFields.get(expr);
                                if (com.jssr.core.RawHtml.class.isAssignableFrom(type)) {
                                    sb.append(indent).append("com.jssr.core.compiler.JssrSecurity.rejectRawHtmlInAttribute(\"")
                                            .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                }
                            } else {
                                int id = varSeq.incrementAndGet();
                                sb.append(indent).append("Object val_raw_").append(id)
                                        .append(" = JssrComponent.resolveProperty(component, ").append(currentScopeVar)
                                        .append(", \"").append(escapeJavaString(expr)).append("\").value();\n");
                                sb.append(indent).append("if (val_raw_").append(id)
                                        .append(" instanceof com.jssr.core.RawHtml) {\n");
                                sb.append(indent).append("    com.jssr.core.compiler.JssrSecurity.rejectRawHtmlInAttribute(\"")
                                        .append(escapeJavaString(expr)).append("\", \"").append(escapeJavaString(activeAttr)).append("\");\n");
                                sb.append(indent).append("}\n");
                            }
                        }
                    }
                }

                if (canDirectCast && recordFields.containsKey(expr)) {
                    Class<?> type = recordFields.get(expr);
                    boolean isQuotedAttr = interp.inTag() && interp.quoteChar() != 0;
                    if (interp.inTag() && interp.quoteChar() == 0 && activeAttr.isEmpty() && (type == boolean.class || type == Boolean.class)) {
                        String attrName = expr.contains(".") ? expr.substring(expr.lastIndexOf('.') + 1) : expr;
                        if (type == boolean.class) {
                            sb.append(indent).append("if (c.").append(expr).append("()) sb.append(\"").append(escapeJavaString(attrName)).append("\");\n");
                        } else {
                            sb.append(indent).append("if (Boolean.TRUE.equals(c.").append(expr).append("())) sb.append(\"").append(escapeJavaString(attrName)).append("\");\n");
                        }
                    } else if (type == boolean.class || type == int.class || type == long.class ||
                        type == double.class || type == float.class || type == short.class || type == byte.class) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("());\n");
                    } else if (type == Boolean.class || type == Integer.class || type == Long.class ||
                        type == Double.class || type == Float.class || type == Short.class || type == Byte.class) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? c.").append(expr).append("() : \"\");\n");
                    } else if (type == char.class) {
                        sb.append(indent).append("sb.append(JssrComponent.escapeHtml(String.valueOf(c.").append(expr).append("())));\n");
                    } else if (type == Character.class) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? JssrComponent.escapeHtml(String.valueOf(c.").append(expr).append("())) : \"\");\n");
                    } else if (com.jssr.core.RawHtml.class.isAssignableFrom(type)) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? c.").append(expr).append("().render() : \"\");\n");
                    } else if (com.jssr.core.SafeUrl.class.isAssignableFrom(type)) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? JssrComponent.escapeHtml(c.").append(expr).append("().render()) : \"\");\n");
                    } else if (com.jssr.core.SafeSrcSet.class.isAssignableFrom(type)) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? JssrComponent.escapeHtml(c.").append(expr).append("().render()) : \"\");\n");
                    } else if (com.jssr.core.SafeUrlList.class.isAssignableFrom(type)) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? JssrComponent.escapeHtml(c.").append(expr).append("().render()) : \"\");\n");
                    } else if (java.util.Optional.class.isAssignableFrom(type)) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null && c.").append(expr).append("().isPresent() ? JssrComponent.escapeHtml(String.valueOf(c.").append(expr).append("().get())) : \"\");\n");
                    } else if (com.jssr.core.BooleanAttribute.class.isAssignableFrom(type)) {
                        sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? c.").append(expr).append("().render() : \"\");\n");
                    } else if (com.jssr.core.HtmlAttribute.class.isAssignableFrom(type)) {
                        if (isQuotedAttr) {
                            sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? JssrComponent.escapeHtml(c.").append(expr).append("().render()) : \"\");\n");
                        } else {
                            sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? c.").append(expr).append("().render() : \"\");\n");
                        }
                    } else if (ComponentTypes.isComponentClass(type)) {
                        if (isQuotedAttr) {
                            sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? JssrComponent.escapeHtml(com.jssr.core.compiler.JssrPrecompiler.renderPrecompiled(c.").append(expr).append("())) : \"\");\n");
                        } else {
                            sb.append(indent).append("sb.append(c.").append(expr).append("() != null ? com.jssr.core.compiler.JssrPrecompiler.renderPrecompiled(c.").append(expr).append("()) : \"\");\n");
                        }
                    } else {
                        sb.append(indent).append("sb.append(JssrComponent.escapeHtml(c.").append(expr).append("() != null ? String.valueOf(c.").append(expr).append("()) : \"\"));\n");
                    }
                } else {
                    generateResolvedInterpolation(interp, sb, currentScopeVar, indent);
                }
                if (mayShadowField) {
                    indent = outerIndent;
                    sb.append(indent).append("}\n");
                }
            } else if (node instanceof TemplateNode.IfNode ifNode) {
                int id = varSeq.incrementAndGet();
                String cond = ifNode.condition();
                String condResVar = "condRes_" + id;
                String thenScopeVar = "thenScope_" + id;

                sb.append(indent).append("com.jssr.core.JssrComponent.ConditionResult ").append(condResVar)
                        .append(" = JssrComponent.evaluateConditionWithBinding(component, ").append(currentScopeVar)
                        .append(", \"").append(escapeJavaString(cond)).append("\");\n");

                sb.append(indent).append("if (").append(condResVar).append(".matches()) {\n");
                sb.append(indent).append("    Map<String, Object> ").append(thenScopeVar).append(" = ").append(currentScopeVar).append(";\n");
                sb.append(indent).append("    if (!").append(condResVar).append(".bindings().isEmpty()) {\n");
                sb.append(indent).append("        ").append(thenScopeVar).append(" = new java.util.HashMap<>(").append(currentScopeVar).append(");\n");
                sb.append(indent).append("        ").append(thenScopeVar).append(".putAll(").append(condResVar).append(".bindings());\n");
                sb.append(indent).append("    }\n");

                generateNodeStatements(ifNode.thenBranch(), componentClass, recordFields, canDirectCast, sb, thenScopeVar, indent + "    ", varSeq, breakTarget, continueTarget);

                if (!ifNode.elseBranch().isEmpty()) {
                    sb.append(indent).append("} else {\n");
                    generateNodeStatements(ifNode.elseBranch(), componentClass, recordFields, canDirectCast, sb, currentScopeVar, indent + "    ", varSeq, breakTarget, continueTarget);
                }
                sb.append(indent).append("}\n");
            } else if (node instanceof TemplateNode.ForNode forNode) {
                int id = varSeq.incrementAndGet();
                String item = forNode.item();
                String collection = forNode.collection();
                String resolvedCollection = "JssrComponent.resolveProperty(component, " + currentScopeVar
                        + ", \"" + escapeJavaString(collection) + "\").value()";
                String collCode = resolvedCollection;
                if (canDirectCast && recordFields.containsKey(collection)) {
                    collCode = currentScopeVar + ".containsKey(\"" + escapeJavaString(collection) + "\") ? "
                            + resolvedCollection + " : c." + collection + "()";
                }

                String varList = "list_" + id;
                String nextScopeVar = "loopScope_" + id;
                String loopTarget = "forLoop_" + id;
                sb.append(indent).append("java.util.List<?> ").append(varList).append(" = JssrComponent.toList(").append(collCode).append(");\n");
                sb.append(indent).append("if (!").append(varList).append(".isEmpty()) {\n");
                sb.append(indent).append("    ").append(loopTarget).append(": for (Object ").append(item).append(" : ").append(varList).append(") {\n");
                sb.append(indent).append("        Map<String, Object> ").append(nextScopeVar).append(" = new java.util.HashMap<>(").append(currentScopeVar).append(");\n");
                sb.append(indent).append("        ").append(nextScopeVar).append(".put(\"").append(item).append("\", ").append(item).append(");\n");

                generateNodeStatements(forNode.body(), componentClass, recordFields, canDirectCast, sb, nextScopeVar, indent + "        ", varSeq, loopTarget, loopTarget);

                sb.append(indent).append("    }\n");

                if (!forNode.elseBranch().isEmpty()) {
                    sb.append(indent).append("} else {\n");
                    generateNodeStatements(forNode.elseBranch(), componentClass, recordFields, canDirectCast, sb, currentScopeVar, indent + "    ", varSeq, breakTarget, continueTarget);
                }
                sb.append(indent).append("}\n");
            } else if (node instanceof TemplateNode.TryNode tryNode) {
                int id = varSeq.incrementAndGet();
                String catchScopeVar = "catchScope_" + id;
                String catchVar = (tryNode.catchVar() == null || tryNode.catchVar().isBlank()) ? "err" : tryNode.catchVar();

                sb.append(indent).append("try {\n");
                sb.append(indent).append("    StringBuilder trySb_").append(id).append(" = new StringBuilder();\n");
                StringBuilder tryBlockCode = new StringBuilder();
                generateNodeStatements(tryNode.tryBody(), componentClass, recordFields, canDirectCast, tryBlockCode, currentScopeVar, indent + "    ", varSeq, breakTarget, continueTarget);
                String tryCode = tryBlockCode.toString().replace("sb.append(", "trySb_" + id + ".append(");
                sb.append(tryCode);
                sb.append(indent).append("    sb.append(trySb_").append(id).append(");\n");

                if (!tryNode.catchBody().isEmpty()) {
                    sb.append(indent).append("} catch (Throwable err_ex_").append(id).append(") {\n");
                    sb.append(indent).append("    Map<String, Object> ").append(catchScopeVar).append(" = new java.util.HashMap<>(").append(currentScopeVar).append(");\n");
                    sb.append(indent).append("    String rawMsg_").append(id).append(" = err_ex_").append(id).append(".getMessage() == null ? err_ex_").append(id).append(".getClass().getSimpleName() : err_ex_").append(id).append(".getMessage();\n");
                    sb.append(indent).append("    String safeMsg_").append(id).append(" = rawMsg_").append(id).append(".replace(\"${\", \"&#36;{\");\n");
                    sb.append(indent).append("    ").append(catchScopeVar).append(".put(\"").append(catchVar).append("\", err_ex_").append(id).append(");\n");
                    sb.append(indent).append("    ").append(catchScopeVar).append(".put(\"").append(catchVar).append(".message\", safeMsg_").append(id).append(");\n");
                    sb.append(indent).append("    ").append(catchScopeVar).append(".put(\"err\", err_ex_").append(id).append(");\n");
                    sb.append(indent).append("    ").append(catchScopeVar).append(".put(\"err.message\", safeMsg_").append(id).append(");\n");

                    generateNodeStatements(tryNode.catchBody(), componentClass, recordFields, canDirectCast, sb, catchScopeVar, indent + "    ", varSeq, breakTarget, continueTarget);
                }

                if (!tryNode.finallyBody().isEmpty()) {
                    sb.append(indent).append("} finally {\n");
                    generateNodeStatements(tryNode.finallyBody(), componentClass, recordFields, canDirectCast, sb, currentScopeVar, indent + "    ", varSeq, breakTarget, continueTarget);
                }

                sb.append(indent).append("}\n");
            } else if (node instanceof TemplateNode.ThrowNode throwNode) {
                String expr = throwNode.expression().replace("'", "").replace("\"", "");
                sb.append(indent).append("if (true) throw new RuntimeException(\"")
                        .append(escapeJavaString(expr)).append("\");\n");
                break;
            } else if (node instanceof TemplateNode.ContinueNode) {
                // Explicit targets keep switch scaffolding from capturing a loop's continue.
                sb.append(indent).append("continue ").append(continueTarget).append(";\n");
                break;
            } else if (node instanceof TemplateNode.BreakNode) {
                sb.append(indent).append("break ").append(breakTarget).append(";\n");
                break;
            } else if (node instanceof TemplateNode.ReturnNode) {
                sb.append(indent).append("return;\n");
                break;
            } else if (node instanceof TemplateNode.SwitchNode switchNode) {
                int id = varSeq.incrementAndGet();
                String expr = switchNode.expression().trim();
                if (expr.startsWith("typeof(") && expr.endsWith(")")) {
                    String targetPath = expr.substring(7, expr.length() - 1).trim();
                    sb.append(indent).append("Object switchObj_").append(id).append(" = JssrComponent.resolveProperty(component, ").append(currentScopeVar).append(", \"")
                            .append(escapeJavaString(targetPath)).append("\").value();\n");
                    sb.append(indent).append("String switchVal_").append(id).append(" = switchObj_").append(id)
                            .append(" != null ? switchObj_").append(id).append(".getClass().getSimpleName() : \"null\";\n");
                } else {
                    sb.append(indent).append("String switchVal_").append(id).append(" = String.valueOf(JssrComponent.resolveProperty(component, ").append(currentScopeVar).append(", \"")
                            .append(escapeJavaString(expr)).append("\").value());\n");
                }

                sb.append(indent).append("boolean fallthrough_").append(id).append(" = false;\n");
                sb.append(indent).append("boolean matchedAny_").append(id).append(" = false;\n");
                sb.append(indent).append("switchLoop_").append(id).append(": do {\n");

                for (Map.Entry<String, List<TemplateNode>> caseEntry : switchNode.cases().entrySet()) {
                    String caseExpr = caseEntry.getKey();
                    String cleanCase = caseExpr.replace("'", "").replace("\"", "");
                    sb.append(indent).append("    if (fallthrough_").append(id).append(" || \"").append(escapeJavaString(cleanCase))
                            .append("\".equalsIgnoreCase(switchVal_").append(id).append(") || switchVal_").append(id).append(".equals(\"")
                            .append(escapeJavaString(cleanCase)).append("\")) {\n");
                    sb.append(indent).append("        fallthrough_").append(id).append(" = true;\n");
                    sb.append(indent).append("        matchedAny_").append(id).append(" = true;\n");

                    generateNodeStatements(caseEntry.getValue(), componentClass, recordFields, canDirectCast,
                            sb, currentScopeVar, indent + "        ", varSeq, "switchLoop_" + id, continueTarget);
                    sb.append(indent).append("    }\n");
                }

                if (!switchNode.defaultBranch().isEmpty()) {
                    sb.append(indent).append("    if (fallthrough_").append(id).append(" || !matchedAny_").append(id).append(") {\n");
                    generateNodeStatements(switchNode.defaultBranch(), componentClass, recordFields, canDirectCast,
                            sb, currentScopeVar, indent + "        ", varSeq, "switchLoop_" + id, continueTarget);
                    sb.append(indent).append("    }\n");
                }

                sb.append(indent).append("} while (false);\n");
            } else if (node instanceof TemplateNode.ComponentNode child) {
                sb.append(indent).append("sb.append(JssrComponent.renderCustomTag(component, ").append(currentScopeVar).append(", \"")
                        .append(escapeJavaString(child.tagName())).append("\", Collections.emptyMap()));\n");
            }
        }
    }

    private void generateResolvedInterpolation(TemplateNode.InterpolationNode interp, StringBuilder sb,
                                               String scopeVar, String indent) {
        String activeAttr = interp.activeAttribute() == null ? "" : interp.activeAttribute();
        sb.append(indent).append("sb.append(JssrComponent.renderInterpolatedExpression(component, ")
                .append(scopeVar).append(", \"").append(escapeJavaString(interp.expression())).append("\", ")
                .append(interp.inTag()).append(", \"").append(escapeJavaString(activeAttr)).append("\", (char) ")
                .append((int) interp.quoteChar()).append("));\n");
    }

    private boolean isAccessibleFromGenerated(Class<?> clazz) {
        if (clazz == null) return false;
        if (clazz.getCanonicalName() == null) return false;
        if (!Modifier.isPublic(clazz.getModifiers())) return false;
        Class<?> curr = clazz.getDeclaringClass();
        while (curr != null) {
            if (!Modifier.isPublic(curr.getModifiers())) {
                return false;
            }
            curr = curr.getDeclaringClass();
        }
        return true;
    }

    private String escapeJavaString(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 32 || c > 126) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private Map<String, Class<?>> getRecordFieldTypes(Class<?> componentClass) {
        Map<String, Class<?>> map = new HashMap<>();
        if (componentClass.isRecord()) {
            for (RecordComponent rc : componentClass.getRecordComponents()) {
                map.put(rc.getName(), rc.getType());
            }
        }
        return map;
    }

    /**
     * Helper to attempt dummy instantiation of a component to retrieve a sample template.
     * The sample must be checked against the actual instance's template before using its compiled AST.
     *
     * @param componentClass Component record class
     * @return Raw template string or null if instantiation fails
     */
    public static String tryExtractTemplate(Class<?> componentClass) {
        try {
            if (componentClass.isRecord()) {
                RecordComponent[] rcs = componentClass.getRecordComponents();
                Class<?>[] paramTypes = new Class<?>[rcs.length];
                Object[] dummyArgs = new Object[rcs.length];
                for (int i = 0; i < rcs.length; i++) {
                    paramTypes[i] = rcs[i].getType();
                    dummyArgs[i] = getDummyValue(rcs[i].getName(), rcs[i].getType());
                }
                Constructor<?> ctor = componentClass.getDeclaredConstructor(paramTypes);
                ctor.setAccessible(true);
                Object dummy = ctor.newInstance(dummyArgs);
                return ComponentTypes.template(dummy);
            } else {
                Constructor<?> ctor = componentClass.getDeclaredConstructor();
                ctor.setAccessible(true);
                Object dummy = ctor.newInstance();
                return ComponentTypes.template(dummy);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static Object getDummyValue(String name, Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0.0d;
        if (type == float.class) return 0.0f;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return '\0';
        return null;
    }
}
