/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class HardcodedCatalogRule extends SourceRule {

    public static final String RULE_ID = "hardcoded-version-catalog";

    private static final String MESSAGE =
            "Multiple versioned identifiers share a family. Verify whether their owning service can enumerate them.";

    private static final Pattern VERSION_START = Pattern.compile("-\\d");

    public HardcodedCatalogRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree node, Void unused) {
                check(context, source, node.getBody());
                return super.visitMethod(node, unused);
            }

            @Override
            public Void visitVariable(VariableTree node, Void unused) {
                check(context, source, node.getInitializer());
                return super.visitVariable(node, unused);
            }
        }.scan(source.tree(), null);
    }

    private void check(RuleContext context, SourceFile source, Tree subtree) {
        Map<String, String> firstVersion = new HashMap<>();
        boolean distinctVersions = Boolean.TRUE.equals(new TreeScanner<Boolean, Void>() {
            @Override
            public Boolean visitLiteral(LiteralTree literal, Void unused) {
                if (literal.getValue() instanceof String value) {
                    Matcher matcher = VERSION_START.matcher(value);
                    if (matcher.find() && matcher.start() > 0) {
                        String existing = firstVersion.putIfAbsent(value.substring(0, matcher.start()), value);
                        return existing != null && !existing.equals(value);
                    }
                }
                return super.visitLiteral(literal, unused);
            }
            @Override
            public Boolean reduce(Boolean next, Boolean previous) {
                return Boolean.TRUE.equals(next) || Boolean.TRUE.equals(previous);
            }
        }.scan(subtree, null));
        if (distinctVersions) {
            report(context, source, subtree, MESSAGE);
        }
    }

}
