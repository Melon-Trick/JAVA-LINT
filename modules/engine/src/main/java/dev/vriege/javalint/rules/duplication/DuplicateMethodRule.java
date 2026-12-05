/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.duplication;

import java.util.HashMap;
import java.util.Map;

import com.sun.source.tree.MethodTree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;

public final class DuplicateMethodRule extends JavaRule {

    public static final String RULE_ID = "duplicate-method";

    private static final String MESSAGE = "This method repeats the body at %s:%d. Extract the shared behavior.";

    private static final int MIN_STATEMENTS = 3;

    public DuplicateMethodRule() {
        super(RULE_ID, Severity.VIOLATION);
    }

    @Override
    public void evaluate(RuleContext context) {
        Map<String, Location> bodies = new HashMap<>();
        for (SourceFile source : context.sources()) {
            new TreeScanner<Void, Void>() {
                @Override
                public Void visitMethod(MethodTree method, Void unused) {
                    if (method.getBody() != null && method.getBody().getStatements().size() >= MIN_STATEMENTS) {
                        Location original = bodies.putIfAbsent(method.getBody().toString(), new Location(source, method));
                        if (original != null) {
                            report(context, source, method, MESSAGE.formatted(context.root().relativize(original.source().path()),
                                    original.source().line(original.method())));
                        }
                    }
                    return super.visitMethod(method, unused);
                }
            }.scan(source.tree(), null);
        }
    }

    private record Location(SourceFile source, MethodTree method) {
    }

}
