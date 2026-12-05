/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import java.util.List;

import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ConstantCaseLabelTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class EnumCandidateRule extends SourceRule {

    public static final String RULE_ID = "enum-candidate";

    private static final int CANDIDATE_LABELS = 3;

    private static final String MESSAGE = "Review whether this closed set of string values belongs in an enum or provider registry.";

    public EnumCandidateRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitSwitch(SwitchTree node, Void unused) {
                check(context, source, node, node.getCases());
                return super.visitSwitch(node, unused);
            }

            @Override
            public Void visitSwitchExpression(SwitchExpressionTree node, Void unused) {
                check(context, source, node, node.getCases());
                return super.visitSwitchExpression(node, unused);
            }
        }.scan(source.tree(), null);
    }

    private void check(RuleContext context, SourceFile source, Tree node, List<? extends CaseTree> cases) {
        long strings = cases.stream().flatMap(entry -> entry.getLabels().stream())
            .filter(entry -> entry instanceof ConstantCaseLabelTree label
                    && label.getConstantExpression() instanceof LiteralTree literal && literal.getValue() instanceof String)
            .limit(CANDIDATE_LABELS).count();
        if (strings == CANDIDATE_LABELS) {
            report(context, source, node, MESSAGE);
        }
    }

}
