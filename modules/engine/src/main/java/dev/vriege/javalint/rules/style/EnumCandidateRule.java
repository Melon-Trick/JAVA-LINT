/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ConstantCaseLabelTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.api.SourceSwitches.Site;

public final class EnumCandidateRule extends JavaRule {

    public static final String RULE_ID = "enum-candidate";

    private static final int CANDIDATE_LABELS = 3;

    private static final String MESSAGE = "Review whether this closed set of string values belongs in an enum or provider registry.";

    public EnumCandidateRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    public void evaluate(RuleContext context) {
        Map<Site, Candidate> unresolved = new LinkedHashMap<>();
        for (SourceFile source : context.sources()) {
            scan(context, source, unresolved);
        }
        context.sourceSwitches().stringCaseCounts(unresolved.keySet()).forEach((site, count) -> {
            if (count >= CANDIDATE_LABELS) {
                Candidate candidate = unresolved.get(site);
                report(context, candidate.source(), candidate.tree(), MESSAGE);
            }
        });
    }

    private void scan(RuleContext context, SourceFile source, Map<Site, Candidate> unresolved) {
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitSwitch(SwitchTree node, Void unused) {
                check(context, source, node, node.getCases(), unresolved);
                return super.visitSwitch(node, unused);
            }

            @Override
            public Void visitSwitchExpression(SwitchExpressionTree node, Void unused) {
                check(context, source, node, node.getCases(), unresolved);
                return super.visitSwitchExpression(node, unused);
            }
        }.scan(source.tree(), null);
    }

    private void check(RuleContext context, SourceFile source, Tree node, List<? extends CaseTree> cases,
            Map<Site, Candidate> unresolved) {
        List<ExpressionTree> possible = cases.stream().flatMap(branch -> branch.getLabels().stream())
            .filter(ConstantCaseLabelTree.class::isInstance).map(ConstantCaseLabelTree.class::cast)
            .map(ConstantCaseLabelTree::getConstantExpression).filter(EnumCandidateRule::couldBeString).toList();
        if (possible.size() < CANDIDATE_LABELS) {
            return;
        }
        long strings = possible.stream().filter(LiteralTree.class::isInstance).limit(CANDIDATE_LABELS).count();
        if (strings >= CANDIDATE_LABELS) {
            report(context, source, node, MESSAGE);
        }
        else {
            long start = source.positions().getStartPosition(source.tree(), node);
            unresolved.put(new Site(source.path(), start), new Candidate(source, node));
        }
    }

    private static boolean couldBeString(ExpressionTree expression) {
        return !(expression instanceof LiteralTree literal) || literal.getValue() instanceof String;
    }

    private record Candidate(SourceFile source, Tree tree) {
    }

}
