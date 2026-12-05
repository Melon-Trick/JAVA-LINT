/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.structure;

import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class LongMethodLogicRule extends SourceRule {

    public static final String RULE_ID = "long-method-logic";

    private static final String MESSAGE = "This body has %d syntax nodes. Extract coherent operations into named helpers.";

    private final int limit;

    public LongMethodLogicRule(int limit) {
        super(RULE_ID, Severity.REVIEW);
        this.limit = limit;
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree method, Void unused) {
                if (method.getBody() != null) {
                    Counter counter = new Counter();
                    counter.scan(method.getBody(), null);
                    if (counter.nodes > limit) {
                        report(context, source, method, MESSAGE.formatted(counter.nodes));
                    }
                }
                return super.visitMethod(method, unused);
            }
        }.scan(source.tree(), null);
    }

    private static final class Counter extends TreeScanner<Void, Void> {

        private int nodes;

        @Override
        public Void scan(Tree tree, Void unused) {
            if (tree != null) {
                this.nodes++;
            }
            return super.scan(tree, unused);
        }

        @Override
        public Void visitMethod(MethodTree method, Void unused) {
            return null;
        }

    }

}
