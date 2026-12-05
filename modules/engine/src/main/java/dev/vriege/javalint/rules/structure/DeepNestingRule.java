/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.structure;

import com.sun.source.tree.IfTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class DeepNestingRule extends SourceRule {

    public static final String RULE_ID = "deep-nesting";

    private static final String MESSAGE = "Executable control flow exceeds %d nested levels.";

    private final int limit;

    public DeepNestingRule(int limit) {
        super(RULE_ID, Severity.VIOLATION);
        this.limit = limit;
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        new TreeScanner<Void, Integer>() {
            @Override
            public Void visitMethod(MethodTree node, Integer depth) {
                return scan(node.getBody(), 0);
            }

            @Override
            public Void visitIf(IfTree node, Integer depth) {
                IfTree branch = node;
                while (true) {
                    scan(branch.getCondition(), depth);
                    scan(branch.getThenStatement(), depth);
                    StatementTree otherwise = branch.getElseStatement();
                    if (!(otherwise instanceof IfTree alternative)) {
                        return scan(otherwise, depth);
                    }
                    // A direct else-if is another branch at the same depth.
                    branch = alternative;
                }
            }

            @Override
            public Void scan(Tree node, Integer depth) {
                if (node == null) {
                    return null;
                }
                int nested = switch (node.getKind()) {
                    case IF, FOR_LOOP, ENHANCED_FOR_LOOP, WHILE_LOOP, DO_WHILE_LOOP, CATCH,
                        TRY, SWITCH, SWITCH_EXPRESSION, SYNCHRONIZED, CONDITIONAL_EXPRESSION -> depth + 1;
                    default -> depth;
                };
                if (depth <= limit && nested > limit) {
                    report(context, source, node, MESSAGE.formatted(limit));
                }
                return super.scan(node, nested);
            }
        }.scan(source.tree(), 0);
    }

}
