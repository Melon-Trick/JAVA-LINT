/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import javax.lang.model.element.Modifier;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

abstract class ExecutableLiteralRule extends SourceRule {

    private final String message;

    private final boolean allowFinalDeclaration;

    ExecutableLiteralRule(String id, Severity severity, String message, boolean allowFinalDeclaration) {
        super(id, severity);
        this.message = message;
        this.allowFinalDeclaration = allowFinalDeclaration;
    }

    @Override
    protected final void evaluate(RuleContext context, SourceFile source) {
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitLiteral(LiteralTree literal, Void unused) {
                if (matches(literal.getValue()) && insideBody(getCurrentPath())) {
                    report(context, source, literal, message);
                }
                return super.visitLiteral(literal, unused);
            }
        }.scan(source.tree(), null);
    }

    protected abstract boolean matches(Object value);

    private boolean insideBody(TreePath path) {
        Tree child = path.getLeaf();
        for (TreePath cursor = path.getParentPath(); cursor != null; cursor = cursor.getParentPath()) {
            Tree tree = cursor.getLeaf();
            if (tree instanceof MethodTree method) {
                return child == method.getBody();
            }
            if (tree instanceof LambdaExpressionTree lambda) {
                return child == lambda.getBody();
            }
            if (tree instanceof ClassTree || namedDeclaration(tree)) {
                return false;
            }
            child = tree;
        }
        return false;
    }

    private boolean namedDeclaration(Tree tree) {
        return this.allowFinalDeclaration && tree instanceof VariableTree variable
                && variable.getModifiers().getFlags().contains(Modifier.FINAL);
    }

}
