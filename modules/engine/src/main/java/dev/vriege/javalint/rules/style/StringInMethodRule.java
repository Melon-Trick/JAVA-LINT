/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class StringInMethodRule extends SourceRule {

    public static final String RULE_ID = "string-in-method";

    private static final String MESSAGE = "Declare this value at its owning boundary as a constant, localized text, or configuration.";

    public StringInMethodRule() {
        super(RULE_ID, Severity.VIOLATION);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitLiteral(LiteralTree literal, Void unused) {
                if (literal.getValue() instanceof String && enclosingMethod(getCurrentPath())) {
                    report(context, source, literal, MESSAGE);
                }
                return super.visitLiteral(literal, unused);
            }
        }.scan(source.tree(), null);
    }

    private static boolean enclosingMethod(TreePath path) {
        for (Tree candidate : path) {
            if (candidate instanceof MethodTree) {
                return true;
            }
        }
        return false;
    }

}
