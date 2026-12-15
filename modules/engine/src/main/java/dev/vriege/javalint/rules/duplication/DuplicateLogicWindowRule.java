/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.duplication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;

public final class DuplicateLogicWindowRule extends JavaRule {

    public static final String RULE_ID = "duplicate-logic-window";

    private static final String MESSAGE = "The statement sequence repeats logic in %s:%d. Consider a shared helper.";

    private static final int MIN_WINDOW_STATEMENTS = 2;

    private final int minimumNodes;

    public DuplicateLogicWindowRule(int minimumNodes) {
        super(RULE_ID, Severity.REVIEW);
        this.minimumNodes = minimumNodes;
    }

    @Override
    public void evaluate(RuleContext context) {
        Map<List<String>, Location> windows = new HashMap<>();
        for (SourceFile source : context.sources()) {
            new TreeScanner<Void, Void>() {
                @Override
                public Void visitBlock(BlockTree block, Void unused) {
                    check(context, source, block, windows);
                    return super.visitBlock(block, unused);
                }
            }.scan(source.tree(), null);
        }
    }

    private void check(RuleContext context, SourceFile source, BlockTree block, Map<List<String>, Location> windows) {
        List<? extends StatementTree> statements = block.getStatements();
        List<Statement> syntax = statements.stream().map(Statement::of).toList();
        for (int first = 0; first <= syntax.size() - MIN_WINDOW_STATEMENTS; first++) {
            List<String> code = fingerprint(syntax, first);
            if (!code.isEmpty()) {
                StatementTree start = statements.get(first);
                Location original = windows.putIfAbsent(code, new Location(source, start, block, first));
                if (original != null && original.precedes(block, first, code.size())) {
                    report(context, source, start, message(context, original));
                    break;
                }
            }
        }
    }

    private List<String> fingerprint(List<Statement> syntax, int first) {
        int nodes = 0;
        List<String> code = new ArrayList<>();
        for (int next = first; next < syntax.size(); next++) {
            Statement statement = syntax.get(next);
            code.add(statement.text());
            nodes += statement.nodes();
            if (code.size() >= MIN_WINDOW_STATEMENTS && nodes >= this.minimumNodes) {
                return List.copyOf(code);
            }
        }
        return List.of();
    }

    private static String message(RuleContext context, Location original) {
        return MESSAGE.formatted(context.root().relativize(original.source().path()),
                original.source().line(original.statement()));
    }

    private record Statement(String text, int nodes) {

        private static Statement of(StatementTree statement) {
            Counter counter = new Counter();
            counter.scan(statement, null);
            return new Statement(statement.toString(), counter.nodes);
        }

    }

    private static final class Counter extends TreeScanner<Void, Void> {

        private int nodes;

        @Override
        public Void scan(Tree node, Void unused) {
            if (node != null) {
                this.nodes++;
            }
            return super.scan(node, unused);
        }

    }

    private record Location(SourceFile source, StatementTree statement, BlockTree block, int index) {

        private boolean precedes(BlockTree currentBlock, int currentIndex, int statementCount) {
            return this.block != currentBlock || currentIndex - this.index >= statementCount;
        }

    }

}
