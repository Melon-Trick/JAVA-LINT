/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.duplication;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.lang.model.element.Modifier;

import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePathScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;

public final class DuplicateConstantRule extends JavaRule {

    public static final String RULE_ID = "duplicate-constant";

    private static final String MESSAGE = "This constant duplicates a declaration at %s:%d.";

    // Java serialization stores the version of each declaring class independently.
    private static final String SERIAL_VERSION_FIELD = "serialVersionUID";

    private static final Set<Modifier> CONSTANT = Set.of(Modifier.STATIC, Modifier.FINAL);

    public DuplicateConstantRule() {
        super(RULE_ID, Severity.VIOLATION);
    }

    @Override
    public void evaluate(RuleContext context) {
        Map<Key, Location> declared = new HashMap<>();
        for (SourceFile source : context.sources()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitVariable(VariableTree node, Void unused) {
                    Tree.Kind owner = getCurrentPath().getParentPath().getLeaf().getKind();
                    boolean constant = node.getModifiers().getFlags().containsAll(CONSTANT)
                            || owner == Tree.Kind.INTERFACE;
                    if (constant && node.getInitializer() instanceof LiteralTree literal && literal.getValue() != null
                            && !serializationVersion(node, literal)) {
                        Object value = literal.getValue();
                        String name = value instanceof String ? null : node.getName().toString();
                        Location original = declared.putIfAbsent(new Key(name, value), new Location(source, node));
                        if (original != null) {
                            report(context, source, node, MESSAGE.formatted(context.root().relativize(original.source().path()),
                                    original.source().line(original.node())));
                        }
                    }
                    return super.visitVariable(node, unused);
                }
            }.scan(source.tree(), null);
        }
    }

    private static boolean serializationVersion(VariableTree node, LiteralTree literal) {
        return literal.getValue() instanceof Long && node.getName().contentEquals(SERIAL_VERSION_FIELD);
    }

    private record Key(String name, Object value) {
    }

    private record Location(SourceFile source, VariableTree node) {
    }

}
