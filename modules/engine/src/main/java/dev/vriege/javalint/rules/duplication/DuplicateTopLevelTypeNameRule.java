/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.duplication;

import java.util.HashMap;
import java.util.Map;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.Tree;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;

public final class DuplicateTopLevelTypeNameRule extends JavaRule {

    public static final String RULE_ID = "duplicate-top-level-type-name";

    private static final String MESSAGE = "A top-level type with this qualified name already exists at %s.";

    private static final String DOT = ".";

    public DuplicateTopLevelTypeNameRule() {
        super(RULE_ID, Severity.VIOLATION);
    }

    @Override
    public void evaluate(RuleContext context) {
        Map<String, SourceFile> names = new HashMap<>();
        for (SourceFile source : context.sources()) {
            for (Tree declaration : source.tree().getTypeDecls()) {
                if (declaration instanceof ClassTree type && !type.getSimpleName().isEmpty()) {
                    String name = source.tree().getPackageName() == null ? type.getSimpleName().toString()
                            : source.tree().getPackageName() + DOT + type.getSimpleName();
                    SourceFile previous = names.putIfAbsent(name, source);
                    if (previous != null) {
                        report(context, source, type, MESSAGE.formatted(context.root().relativize(previous.path())));
                    }
                }
            }
        }
    }

}
